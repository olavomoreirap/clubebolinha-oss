package br.com.clubebolinha.series;

import br.com.clubebolinha.ddragon.DataDragon;
import br.com.clubebolinha.config.ApiException;
import br.com.clubebolinha.profile.ProfileService;
import br.com.clubebolinha.profile.ProfileService.Player;
import br.com.clubebolinha.user.AppUser;
import br.com.clubebolinha.user.UserRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SeriesService {

    public record Summary(Long id, int format, String status, String creatorName, Instant createdAt, int winsA, int winsB,
                          List<TeamMember> teamA, List<TeamMember> teamB) {
    }

    /** Jogador atual de um time, para os avatares da lista. */
    public record TeamMember(Long userId, String name, Integer profileIconId) {
    }

    public record Member(Long userId, String name, String gameName, String tagLine, Integer profileIconId) {
    }

    public record PlayerLine(Long userId, String champion, int kills, int deaths, int assists, Integer cs, Integer level) {
    }

    /** Item no slot: id do Data Dragon e quantidade (ex.: 2 Poro-Snax). */
    public record ItemView(int id, int count) {
    }

    /** championId = id do champion.json (null: ícone genérico). items sempre tem 7 posições; null = slot vazio. */
    public record GamePlayerView(Long userId, String name, String team, String champion, String championId, int kills,
                                 int deaths, int assists, Integer cs, Integer level, List<ItemView> items) {
    }

    public record GameView(int number, String winner, Instant playedAt, Integer durationSeconds, String source,
                           String createdByName, String ddragonVersion, List<GamePlayerView> players) {
    }

    /** Entrada ou saída de jogador no meio da série, depois de afterGame jogos. */
    public record Change(int afterGame, String kind, Long userId, String name, String team) {
    }

    public record Detail(Long id, int format, int winsNeeded, String status, Long creatorId, String creatorName,
                         Instant createdAt, int winsA, int winsB, boolean canCancel, boolean canFinish, boolean canSubstitute, boolean canRecord,
                         boolean canCorrect, List<Member> teamA, List<Member> teamB, List<Change> changes, List<GameView> games,
                         br.com.clubebolinha.bode.BodeService.View bode) {
    }

    private final SeriesRepository series;
    private final SeriesPlayerRepository seriesPlayers;
    private final SeriesGameRepository games;
    private final SeriesGamePlayerRepository gamePlayers;
    private final UserRepository users;
    private final ProfileService profiles;
    private final TeamDrawer drawer;
    private final DataDragon dragon;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    private final br.com.clubebolinha.bode.BodeService bode;

    /** Campeão (id do Data Dragon) e itens por slot de um jogador, já no formato do banco. */
    record Build(String championId, String items) {
    }

    public SeriesService(SeriesRepository series, SeriesPlayerRepository seriesPlayers, SeriesGameRepository games,
                         SeriesGamePlayerRepository gamePlayers, UserRepository users, ProfileService profiles, TeamDrawer drawer,
                         DataDragon dragon, org.springframework.jdbc.core.JdbcTemplate jdbc,
                         br.com.clubebolinha.bode.BodeService bode) {
        this.bode = bode;
        this.jdbc = jdbc;
        this.series = series;
        this.seriesPlayers = seriesPlayers;
        this.games = games;
        this.gamePlayers = gamePlayers;
        this.users = users;
        this.profiles = profiles;
        this.drawer = drawer;
        this.dragon = dragon;
    }

    @Transactional
    public Detail create(String username, Integer format, List<Long> playerIds) {
        int fmt = format == null ? 5 : format;
        if (fmt != 1 && fmt != 3 && fmt != 5) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "O formato precisa ser MD1, MD3 ou MD5.");
        }
        AppUser me = user(username);
        Series s = series.save(new Series(fmt, me.getId()));
        placeTeams(s.getId(), playerIds);
        return detail(s, me);
    }

    /** Encerra a série na mão, guardando o placar do jeito que está (diferente de cancelar). */
    @Transactional
    public Detail finish(String username, Long id) {
        AppUser me = user(username);
        Series s = find(id);
        if (!me.isAdmin() && !s.getCreatorId().equals(me.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Só quem criou a série ou um admin pode encerrar.");
        }
        if (s.getStatus() != Series.Status.ABERTA) {
            throw new ApiException(HttpStatus.CONFLICT, "Essa série já acabou.");
        }
        s.finish(Series.Status.ENCERRADA_ANTES);
        series.save(s);
        return detail(s, me);
    }

    /** Troca um jogador por outro no mesmo time. Os jogos já feitos guardam quem jogou. */
    @Transactional
    public Detail substitute(String username, Long id, Long leavingId, Long enteringId) {
        AppUser me = user(username);
        Series s = find(id);
        if (s.getStatus() != Series.Status.ABERTA) {
            throw new ApiException(HttpStatus.CONFLICT, "Essa série já acabou.");
        }
        List<SeriesPlayer> all = seriesPlayers.findAllBySeriesId(id);
        boolean member = all.stream().anyMatch(p -> p.isCurrent() && p.getUserId().equals(me.getId()));
        if (!member && !me.isAdmin()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Só quem joga a série (ou um admin) pode trocar jogador.");
        }
        SeriesPlayer leaving = all.stream().filter(p -> p.isCurrent() && p.getUserId().equals(leavingId)).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Quem sai precisa estar na série agora."));
        if (all.stream().anyMatch(p -> p.getUserId().equals(enteringId))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Esse jogador já esteve na série.");
        }
        boolean eligible = profiles.players().stream().anyMatch(p -> p.userId().equals(enteringId));
        if (!eligible) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Quem entra precisa ter conta ativa e Riot ID vinculado.");
        }
        int after = (int) games.countBySeriesId(id);
        leaving.leave(after);
        seriesPlayers.save(leaving);
        seriesPlayers.save(SeriesPlayer.substitute(id, enteringId, leaving.getTeam(), after));
        return detail(s, me);
    }

    @Transactional
    public Detail cancel(String username, Long id) {
        AppUser me = user(username);
        Series s = find(id);
        if (!me.isAdmin() && !s.getCreatorId().equals(me.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Só quem criou a série ou um admin pode cancelar.");
        }
        if (s.getStatus() != Series.Status.ABERTA) {
            throw new ApiException(HttpStatus.CONFLICT, "Essa série já acabou.");
        }
        s.finish(Series.Status.CANCELADA);
        series.save(s);
        return detail(s, me);
    }

    /**
     * Único caminho para registrar um jogo (à mão ou pelo programinha). Os 10 jogadores do jogo precisam ser
     * exatamente os da série; a série encerra sozinha quando um time chega à maioria.
     */
    @Transactional
    public Series registerGame(Long seriesId, String winner, Integer durationSeconds, SeriesGame.Source source,
                               Long createdBy, List<PlayerLine> lines) {
        insertGame(seriesId, winner, durationSeconds, source, createdBy, lines, null, Map.of());
        return find(seriesId);
    }

    private SeriesGame insertGame(Long seriesId, String winner, Integer durationSeconds, SeriesGame.Source source,
                                  Long createdBy, List<PlayerLine> lines, String submissionId,
                                  Map<Long, Build> builds) {
        Series s = find(seriesId);
        if (s.getStatus() != Series.Status.ABERTA) {
            throw new ApiException(HttpStatus.CONFLICT, "Essa série já acabou.");
        }
        checkGame(seriesId, winner, durationSeconds, lines);
        int number = (int) games.countBySeriesId(seriesId) + 1;
        SeriesGame fresh = new SeriesGame(seriesId, number, winner, durationSeconds, source, createdBy);
        fresh.setSubmissionId(submissionId);
        if (!builds.isEmpty()) {
            fresh.setDdragonVersion(dragon.catalog().version());
        }
        SeriesGame g = games.saveAndFlush(fresh);
        saveLines(g.getId(), lines, builds);
        recalc(s);
        return g;
    }

    /**
     * Jogo enviado pelo programinha. Casa os 10 Riot IDs com o elenco atual de uma única série aberta, descobre
     * qual lado (ORDER/CHAOS) é o time A pelos jogadores e tira o vencedor do Result de quem enviou.
     * Envio repetido (mesmo submissionId, ou o mesmo placar mandado por outro jogador) devolve o jogo já registrado.
     * Os envios passam um por vez (trava no banco) para dois PCs não registrarem o mesmo jogo juntos.
     */
    @Transactional
    public LiveGame.Outcome ingest(Long senderId, LiveGame live) {
        // um envio por vez, mesmo com duas cópias do back: a linha fica travada até o fim da transação
        jdbc.queryForObject("SELECT name FROM app_locks WHERE name = 'ingest' FOR UPDATE", String.class);
        var known = games.findBySubmissionId(live.submissionId());
        if (known.isPresent()) {
            return outcome(known.get(), true);
        }
        if (!"KIWI".equals(live.gameMode())) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Esse jogo não é ARAM Mayhem (modo KIWI); veio " + live.gameMode() + ". Nada foi registrado.");
        }
        List<LiveGame.Player> lp = live.players();
        if (lp.size() != 10) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "O jogo precisa ter 10 jogadores; veio com " + lp.size() + ".");
        }
        Map<String, Long> byRiot = new HashMap<>();
        for (Player p : profiles.players()) {
            byRiot.put(riotKey(p.gameName() + "#" + p.tagLine()), p.userId());
        }
        Map<Long, LiveGame.Player> byUser = new HashMap<>();
        List<String> unknown = new ArrayList<>();
        for (LiveGame.Player p : lp) {
            Long uid = byRiot.get(riotKey(p.riotId()));
            if (uid == null) {
                unknown.add(p.riotId());
            } else if (byUser.put(uid, p) != null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "O mesmo jogador aparece duas vezes no jogo.");
            }
        }
        if (!unknown.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "Esses Riot IDs não estão vinculados a ninguém do clube (com conta ativa): "
                    + String.join(", ", unknown) + ". Vincule no perfil e envie de novo.");
        }
        Long senderUser = byRiot.get(riotKey(live.senderRiotId()));
        if (senderUser == null || !byUser.containsKey(senderUser)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Quem enviou (activePlayer) não está entre os 10 jogadores do jogo.");
        }
        if (!senderUser.equals(senderId)) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "Essa chave do programinha é de outra conta: o jogo foi enviado do PC de " + live.senderRiotId() + ".");
        }
        List<PlayerLine> lines = byUser.entrySet().stream().map(e -> new PlayerLine(e.getKey(), e.getValue().champion(),
                e.getValue().kills(), e.getValue().deaths(), e.getValue().assists(), e.getValue().cs(), e.getValue().level()))
                .toList();

        Map<Long, Build> builds = new HashMap<>();
        byUser.forEach((uid, p) -> builds.put(uid, new Build(dragon.resolveChampion(p.rawChampion(), p.champion()),
                Builds.encode(p.items()))));

        // Mesmo placar já registrado (outro jogador da partida enviou antes)? Vale também para série que já fechou.
        Set<Long> ids = byUser.keySet();
        List<Series> sameRoster = series.findAll().stream().filter(s -> currentRoster(s.getId()).equals(ids)).toList();
        Set<String> fp = fingerprint(lines);
        for (Series s : sameRoster) {
            List<SeriesGame> sg = games.findAllBySeriesIdOrderByNumberAsc(s.getId());
            Map<Long, List<SeriesGamePlayer>> rows = gamePlayers.findAllByGameIdIn(sg.stream().map(SeriesGame::getId).toList())
                    .stream().collect(Collectors.groupingBy(SeriesGamePlayer::getGameId));
            for (SeriesGame g : sg) {
                if (fp.equals(fingerprintRows(rows.getOrDefault(g.getId(), List.of())))) {
                    return outcome(g, true);
                }
            }
        }

        List<Series> open = sameRoster.stream().filter(s -> s.getStatus() == Series.Status.ABERTA).toList();
        if (open.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "Nenhuma série aberta tem exatamente esses 10 jogadores. "
                    + "Confira o elenco da série (ou troque o jogador) e envie de novo.");
        }
        if (open.size() > 1) {
            throw new ApiException(HttpStatus.CONFLICT, "Mais de uma série aberta tem esses 10 jogadores ("
                    + open.stream().map(s -> "#" + s.getId()).collect(Collectors.joining(", "))
                    + "). Encerre ou cancele a que sobrou e envie de novo.");
        }
        Series s = open.get(0);
        Map<String, Set<Long>> team = new HashMap<>();
        seriesPlayers.findAllBySeriesId(s.getId()).stream().filter(SeriesPlayer::isCurrent)
                .forEach(p -> team.computeIfAbsent(p.getTeam(), k -> new HashSet<>()).add(p.getUserId()));
        Set<Long> order = byUser.entrySet().stream().filter(e -> "ORDER".equals(e.getValue().side()))
                .map(Map.Entry::getKey).collect(Collectors.toSet());
        Set<Long> chaos = byUser.entrySet().stream().filter(e -> "CHAOS".equals(e.getValue().side()))
                .map(Map.Entry::getKey).collect(Collectors.toSet());
        String orderTeam;
        if (order.equals(team.get("A")) && chaos.equals(team.get("B"))) {
            orderTeam = "A";
        } else if (order.equals(team.get("B")) && chaos.equals(team.get("A"))) {
            orderTeam = "B";
        } else {
            throw new ApiException(HttpStatus.CONFLICT, "Os lados do jogo não batem com os times da série #" + s.getId()
                    + ": cada lado precisa ser exatamente o time A ou o time B. Lance à mão se os times mudaram.");
        }
        String chaosTeam = orderTeam.equals("A") ? "B" : "A";
        String senderTeam = "ORDER".equals(byUser.get(senderUser).side()) ? orderTeam : chaosTeam;
        String winner = "Win".equals(live.result()) ? senderTeam : (senderTeam.equals("A") ? "B" : "A");
        SeriesGame g = insertGame(s.getId(), winner, live.durationSeconds(), SeriesGame.Source.PROGRAMINHA, senderId,
                lines, live.submissionId(), builds);
        return outcome(g, false);
    }

    private LiveGame.Outcome outcome(SeriesGame g, boolean duplicate) {
        Series s = find(g.getSeriesId());
        List<SeriesGame> all = games.findAllBySeriesIdOrderByNumberAsc(s.getId());
        return new LiveGame.Outcome(s.getId(), g.getNumber(), g.getWinner(), duplicate, wins(all, "A"), wins(all, "B"),
                s.getStatus().name());
    }

    private Set<Long> currentRoster(Long seriesId) {
        return seriesPlayers.findAllBySeriesId(seriesId).stream().filter(SeriesPlayer::isCurrent)
                .map(SeriesPlayer::getUserId).collect(Collectors.toSet());
    }

    private static Set<String> fingerprint(List<PlayerLine> lines) {
        return lines.stream().map(p -> p.userId() + ":" + p.champion().trim().toLowerCase(Locale.ROOT) + ":" + p.kills()
                + "/" + p.deaths() + "/" + p.assists()).collect(Collectors.toSet());
    }

    private static Set<String> fingerprintRows(List<SeriesGamePlayer> rows) {
        return rows.stream().map(p -> p.getUserId() + ":" + p.getChampion().trim().toLowerCase(Locale.ROOT) + ":"
                + p.getKills() + "/" + p.getDeaths() + "/" + p.getAssists()).collect(Collectors.toSet());
    }

    /** Riot ID sem diferenciar maiúsculas nem espaços nas pontas. */
    static String riotKey(String riotId) {
        return riotId == null ? "" : riotId.trim().toLowerCase(Locale.ROOT);
    }

    /** Lançamento à mão: qualquer jogador da série (ou admin). */
    @Transactional
    public Detail recordManual(String username, Long seriesId, String winner, Integer durationSeconds, List<PlayerLine> lines) {
        AppUser me = user(username);
        Series s = find(seriesId);
        boolean member = seriesPlayers.findAllBySeriesId(seriesId).stream()
                .anyMatch(p -> p.isCurrent() && p.getUserId().equals(me.getId()));
        if (!member && !me.isAdmin()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Só quem joga a série pode lançar o resultado.");
        }
        registerGame(seriesId, winner, durationSeconds, SeriesGame.Source.MANUAL, me.getId(), lines);
        return detail(s, me);
    }

    /** Admin troca vencedor, duração e linhas de um jogo; o estado da série é recalculado (pode reabrir). */
    @Transactional
    public Detail editGame(String username, Long seriesId, int number, String winner, Integer durationSeconds, List<PlayerLine> lines) {
        AppUser me = adminOnly(username);
        Series s = correctable(seriesId);
        SeriesGame g = games.findBySeriesIdAndNumber(seriesId, number)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Jogo não encontrado."));
        checkGame(seriesId, winner, durationSeconds, lines);
        g.setWinner(winner);
        g.setDurationSeconds(durationSeconds);
        games.save(g);
        // corrigir o placar não pode apagar a build: mantém ids e itens de quem continua com o mesmo campeão
        Map<Long, SeriesGamePlayer> old = gamePlayers.findAllByGameIdIn(List.of(g.getId())).stream()
                .collect(Collectors.toMap(SeriesGamePlayer::getUserId, r -> r));
        Map<Long, Build> keep = new HashMap<>();
        for (PlayerLine l : lines) {
            SeriesGamePlayer o = old.get(l.userId());
            if (o != null && (o.getItems() != null || o.getChampionId() != null)
                    && o.getChampion().equalsIgnoreCase(l.champion().trim())) {
                keep.put(l.userId(), new Build(o.getChampionId(), o.getItems()));
            }
        }
        gamePlayers.deleteAllByGameId(g.getId());
        gamePlayers.flush();
        saveLines(g.getId(), lines, keep);
        recalc(s);
        return detail(s, me);
    }

    @Transactional
    public Detail deleteGame(String username, Long seriesId, int number) {
        AppUser me = adminOnly(username);
        Series s = correctable(seriesId);
        SeriesGame g = games.findBySeriesIdAndNumber(seriesId, number)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Jogo não encontrado."));
        gamePlayers.deleteAllByGameId(g.getId());
        games.delete(g);
        games.flush();
        int n = 1;
        for (SeriesGame other : games.findAllBySeriesIdOrderByNumberAsc(seriesId)) {
            if (other.getNumber() != n) {
                other.setNumber(n);
                games.saveAndFlush(other);
            }
            n++;
        }
        recalc(s);
        return detail(s, me);
    }

    private Series correctable(Long seriesId) {
        Series s = find(seriesId);
        if (s.getStatus() == Series.Status.CANCELADA) {
            throw new ApiException(HttpStatus.CONFLICT, "Série cancelada não pode ser corrigida.");
        }
        return s;
    }

    /** Admin apaga de vez uma série que já acabou: os filhos saem antes do pai, numa transação só. */
    @Transactional
    public void delete(String username, Long id) {
        if (!user(username).isAdmin()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Só admin pode excluir uma série.");
        }
        Series s = series.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Série não encontrada."));
        if (s.getStatus() == Series.Status.ABERTA) {
            throw new ApiException(HttpStatus.CONFLICT, "Cancele ou encerre antes de excluir.");
        }
        List<SeriesGame> played = games.findAllBySeriesIdOrderByNumberAsc(id);
        played.forEach(g -> gamePlayers.deleteAllByGameId(g.getId()));
        gamePlayers.flush();
        games.deleteAllInBatch(played);
        seriesPlayers.deleteAllBySeriesId(id);
        seriesPlayers.flush();
        series.delete(s);
    }

    private AppUser adminOnly(String username) {
        AppUser me = user(username);
        if (!me.isAdmin()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Só admin corrige ou apaga jogos.");
        }
        return me;
    }

    /** Recalcula o estado pelo placar: encerra com maioria, reabre se deixou de ter vencedor. */
    private void recalc(Series s) {
        List<SeriesGame> all = games.findAllBySeriesIdOrderByNumberAsc(s.getId());
        boolean decided = wins(all, "A") >= s.winsNeeded() || wins(all, "B") >= s.winsNeeded();
        boolean justFinished = decided && s.getStatus() == Series.Status.ABERTA;
        if (decided && s.getStatus() == Series.Status.ABERTA) {
            s.finish(Series.Status.ENCERRADA);
            series.save(s);
        } else if (!decided && s.getStatus() == Series.Status.ENCERRADA) {
            s.reopen();
            series.save(s);
        }
        String loser = s.getStatus() != Series.Status.ENCERRADA ? null : wins(all, "A") > wins(all, "B") ? "B" : "A";
        bode.seriesRecalculated(s.getId(), justFinished, loser);
    }

    private void checkGame(Long seriesId, String winner, Integer durationSeconds, List<PlayerLine> lines) {
        if (!"A".equals(winner) && !"B".equals(winner)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "O vencedor precisa ser o time A ou B.");
        }
        if (durationSeconds != null && (durationSeconds < 0 || durationSeconds > 24 * 3600)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Duração inválida.");
        }
        Set<Long> expected = seriesPlayers.findAllBySeriesId(seriesId).stream().filter(SeriesPlayer::isCurrent)
                .map(SeriesPlayer::getUserId).collect(Collectors.toSet());
        List<PlayerLine> l = lines == null ? List.of() : lines;
        Set<Long> got = l.stream().map(PlayerLine::userId).collect(Collectors.toSet());
        if (l.size() != 10 || !got.equals(expected)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "O jogo precisa ter exatamente os 10 jogadores que estão na série agora.");
        }
        for (PlayerLine p : l) {
            if (p.champion() == null || p.champion().isBlank() || p.champion().length() > 40) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Informe o campeão de cada jogador.");
            }
            if (p.kills() < 0 || p.deaths() < 0 || p.assists() < 0
                    || (p.cs() != null && p.cs() < 0) || (p.level() != null && (p.level() < 1 || p.level() > 30))) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "K/D/A, CS e nível não podem ser negativos (nível de 1 a 30).");
            }
        }
    }

    private void saveLines(Long gameId, List<PlayerLine> lines, Map<Long, Build> builds) {
        gamePlayers.saveAll(lines.stream().map(p -> {
            var row = new SeriesGamePlayer(gameId, p.userId(), p.champion().trim(), p.kills(), p.deaths(), p.assists(),
                    p.cs(), p.level());
            Build b = builds.get(p.userId());
            if (b != null) {
                row.setBuild(b.championId(), b.items());
            }
            return row;
        }).toList());
    }

    @Transactional(readOnly = true)
    public List<Summary> list() {
        List<Series> all = series.findAll();
        Map<Long, AppUser> byId = usersById(all.stream().map(Series::getCreatorId).collect(Collectors.toSet()));
        // Uma busca só pelos jogadores de todas as séries (sem N+1); quem saiu por troca (left_at) fica de fora.
        Map<Long, List<SeriesPlayer>> current = seriesPlayers.findAllBySeriesIdInOrderByIdAsc(all.stream().map(Series::getId).toList()).stream()
                .filter(SeriesPlayer::isCurrent).collect(Collectors.groupingBy(SeriesPlayer::getSeriesId));
        Map<Long, Player> info = profiles.players().stream().collect(Collectors.toMap(Player::userId, Function.identity()));
        Map<Long, AppUser> names = usersById(current.values().stream().flatMap(List::stream).map(SeriesPlayer::getUserId)
                .collect(Collectors.toSet()));
        return all.stream()
                .sorted(Comparator.comparing((Series s) -> s.getStatus() != Series.Status.ABERTA)
                        .thenComparing(Series::getCreatedAt, Comparator.reverseOrder()))
                .map(s -> {
                    List<SeriesGame> g = games.findAllBySeriesIdOrderByNumberAsc(s.getId());
                    return new Summary(s.getId(), s.getFormat(), s.getStatus().name(),
                            byId.get(s.getCreatorId()).getUsername(), s.getCreatedAt(), wins(g, "A"), wins(g, "B"),
                            teamOf(current.getOrDefault(s.getId(), List.of()), "A", info, names),
                            teamOf(current.getOrDefault(s.getId(), List.of()), "B", info, names));
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public Detail get(String username, Long id) {
        return detail(find(id), user(username));
    }

    private void placeTeams(Long seriesId, List<Long> playerIds) {
        List<Long> ids = playerIds == null ? List.of() : playerIds;
        if (ids.size() != 10 || ids.stream().distinct().count() != 10) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Escolha exatamente 10 jogadores diferentes.");
        }
        Set<Long> eligible = profiles.players().stream().map(Player::userId).collect(Collectors.toSet());
        if (!eligible.containsAll(ids)) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Todos precisam ter conta ativa e Riot ID vinculado.");
        }
        TeamDrawer.Teams<Long> teams = drawer.draw(ids);
        List<SeriesPlayer> rows = new ArrayList<>();
        teams.a().forEach(u -> rows.add(new SeriesPlayer(seriesId, u, "A")));
        teams.b().forEach(u -> rows.add(new SeriesPlayer(seriesId, u, "B")));
        seriesPlayers.saveAll(rows);
    }

    private Detail detail(Series s, AppUser me) {
        List<SeriesPlayer> sp = seriesPlayers.findAllBySeriesId(s.getId());
        Map<Long, Player> info = profiles.players().stream().collect(Collectors.toMap(Player::userId, Function.identity()));
        Map<Long, AppUser> names = usersById(sp.stream().map(SeriesPlayer::getUserId).collect(Collectors.toSet()));
        List<SeriesPlayer> now = sp.stream().filter(SeriesPlayer::isCurrent).toList();
        List<Member> a = members(now, "A", info, names);
        List<Member> b = members(now, "B", info, names);
        List<Change> changes = new ArrayList<>();
        for (SeriesPlayer p : sp) {
            String nm = nameOf(p.getUserId(), info, names);
            if (p.getJoinedAfterGame() != null) {
                changes.add(new Change(p.getJoinedAfterGame(), "ENTROU", p.getUserId(), nm, p.getTeam()));
            }
            if (p.getLeftAfterGame() != null) {
                changes.add(new Change(p.getLeftAfterGame(), "SAIU", p.getUserId(), nm, p.getTeam()));
            }
        }
        changes.sort(Comparator.comparingInt(Change::afterGame));
        List<SeriesGame> g = games.findAllBySeriesIdOrderByNumberAsc(s.getId());
        Map<Long, List<SeriesGamePlayer>> lines = gamePlayers.findAllByGameIdIn(g.stream().map(SeriesGame::getId).toList())
                .stream().collect(Collectors.groupingBy(SeriesGamePlayer::getGameId));
        boolean open = s.getStatus() == Series.Status.ABERTA;
        String creator = usersById(Set.of(s.getCreatorId())).get(s.getCreatorId()).getUsername();
        return new Detail(s.getId(), s.getFormat(), s.winsNeeded(), s.getStatus().name(), s.getCreatorId(), creator,
                s.getCreatedAt(), wins(g, "A"), wins(g, "B"),
                open && (me.isAdmin() || s.getCreatorId().equals(me.getId())),
                open && (me.isAdmin() || s.getCreatorId().equals(me.getId())),
                open && (me.isAdmin() || now.stream().anyMatch(p -> p.getUserId().equals(me.getId()))),
                open && (me.isAdmin() || now.stream().anyMatch(p -> p.getUserId().equals(me.getId()))),
                me.isAdmin() && s.getStatus() != Series.Status.CANCELADA, a, b, changes,
                g.stream().map(x -> gameView(x, lines.getOrDefault(x.getId(), List.of()), sp, info, names)).toList(),
                bode.forSeries(s.getId(), me.getId()));
    }

    private GameView gameView(SeriesGame x, List<SeriesGamePlayer> rows, List<SeriesPlayer> sp, Map<Long, Player> info,
                              Map<Long, AppUser> names) {
        Map<Long, String> teamOf = sp.stream().collect(Collectors.toMap(SeriesPlayer::getUserId, SeriesPlayer::getTeam));
        List<GamePlayerView> players = rows.stream()
                .sorted(Comparator.comparing((SeriesGamePlayer r) -> teamOf.get(r.getUserId())))
                .map(r -> new GamePlayerView(r.getUserId(), nameOf(r.getUserId(), info, names), teamOf.get(r.getUserId()),
                        r.getChampion(), r.getChampionId() != null ? r.getChampionId() : dragon.resolveChampion(null, r.getChampion()),
                        r.getKills(), r.getDeaths(), r.getAssists(), r.getCs(), r.getLevel(), Builds.decode(r.getItems())))
                .toList();
        String by = x.getCreatedBy() == null ? null : usersById(Set.of(x.getCreatedBy())).get(x.getCreatedBy()).getUsername();
        return new GameView(x.getNumber(), x.getWinner(), x.getPlayedAt(), x.getDurationSeconds(), x.getSource().name(), by,
                x.getDdragonVersion(), players);
    }

    private String nameOf(Long userId, Map<Long, Player> info, Map<Long, AppUser> names) {
        Player pl = info.get(userId);
        return pl != null ? pl.name() : names.get(userId).getUsername();
    }

    private List<TeamMember> teamOf(List<SeriesPlayer> sp, String team, Map<Long, Player> info, Map<Long, AppUser> names) {
        return sp.stream().filter(p -> p.getTeam().equals(team)).map(p -> {
            Player pl = info.get(p.getUserId());
            return new TeamMember(p.getUserId(), nameOf(p.getUserId(), info, names), pl == null ? null : pl.profileIconId());
        }).toList();
    }

    private List<Member> members(List<SeriesPlayer> sp, String team, Map<Long, Player> info, Map<Long, AppUser> names) {
        return sp.stream().filter(p -> p.getTeam().equals(team)).map(p -> {
            Player pl = info.get(p.getUserId());
            String name = pl != null ? pl.name() : names.get(p.getUserId()).getUsername();
            return new Member(p.getUserId(), name, pl == null ? null : pl.gameName(), pl == null ? null : pl.tagLine(),
                    pl == null ? null : pl.profileIconId());
        }).toList();
    }

    private static int wins(List<SeriesGame> g, String team) {
        return (int) g.stream().filter(x -> x.getWinner().equals(team)).count();
    }

    private Map<Long, AppUser> usersById(Set<Long> ids) {
        return users.findAllById(ids).stream().collect(Collectors.toMap(AppUser::getId, Function.identity()));
    }

    private Series find(Long id) {
        return series.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Série não encontrada."));
    }

    private AppUser user(String username) {
        return users.findByUsername(username)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Sessão inválida."));
    }
}
