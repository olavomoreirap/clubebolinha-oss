package br.com.clubebolinha.arena;

import br.com.clubebolinha.config.ApiException;
import br.com.clubebolinha.ddragon.DataDragon;
import br.com.clubebolinha.profile.ProfileService;
import br.com.clubebolinha.profile.ProfileService.Player;
import br.com.clubebolinha.riot.dto.MatchDto;
import br.com.clubebolinha.riot.dto.ParticipantDto;
import br.com.clubebolinha.series.SeriesService.Member;
import br.com.clubebolinha.series.TeamDrawer;
import br.com.clubebolinha.user.AppUser;
import br.com.clubebolinha.user.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Noite de Arena: trios sorteados ao acaso (sem re-sorteio), troca de jogador 1 por 1 no mesmo trio e as partidas
 * da Riot que o grupo jogou. A busca na Riot fica no ArenaFetcher (fora de transação); aqui só banco.
 */
@Service
public class ArenaService {

    public static final int MIN_PLAYERS = 4;
    public static final int MAX_PLAYERS = 16;
    /** A noite fecha sozinha depois disso. */
    public static final Duration MAX_OPEN = Duration.ofHours(6);

    public record Summary(Long id, String status, String creatorName, Instant createdAt, Instant closedAt, int players,
                          int rounds, int matches) {
    }

    public record TeamView(int number, List<Member> members) {
    }

    public record Change(String kind, Long userId, String name, int team, Instant at) {
    }

    /** icon = URL do PNG (null: o front mostra o ícone genérico). */
    public record AugmentView(Integer id, String name, String icon, String iconSmall,
                              ArenaAugments.Rarity rarity) {
    }

    /** items: 7 ids de item (null = slot vazio). augments: até 6, na ordem do jogo (null = vazio). team 0 = partida sem rodada. */
    public record MatchPlayerView(Long userId, String name, int team, Integer subteamId, Integer placement, String champion,
                                  String championId, int kills, int deaths, int assists, Integer damage, Integer healing,
                                  List<Integer> items, List<AugmentView> augments) {
    }

    public record MatchView(String matchId, Instant startedAt, Integer durationSeconds, int queueId, String ddragonVersion,
                            List<MatchPlayerView> players, br.com.clubebolinha.bode.BodeService.View bode) {
    }

    /** status: AGUARDANDO (sem partida ainda), JOGADA ou PULADA. match só existe na JOGADA. */
    public record RoundView(int number, Instant drawnAt, String status, List<TeamView> teams, List<Change> changes,
                            MatchView match) {
    }

    public record Detail(Long id, String status, Long creatorId, String creatorName, Instant createdAt, Instant closedAt,
                         Instant closesAt, Instant lastFetchedAt, String lastFetchNote, boolean canCancel, boolean canClose,
                         boolean canSubstitute, boolean canFetch, boolean canDraw, boolean canSkip, boolean canEditList,
                         String drawBlock, List<Member> roster, List<RoundView> rounds, List<MatchView> otherMatches) {
    }

    /** Uma linha pronta para gravar: quem da noite jogou a partida e o que ele fez. */
    record Line(Long userId, ParticipantDto p) {
    }

    private final ArenaNightRepository nights;
    private final ArenaPlayerRepository players;
    private final ArenaMatchRepository matches;
    private final ArenaMatchPlayerRepository matchPlayers;
    private final ArenaRoundRepository rounds;
    private final ArenaRoundPlayerRepository roundPlayers;
    private final UserRepository users;
    private final ProfileService profiles;
    private final TeamDrawer drawer;
    private final DataDragon dragon;
    private final ArenaAugments augments;
    private final br.com.clubebolinha.bode.BodeService bode;

    public ArenaService(ArenaNightRepository nights, ArenaPlayerRepository players, ArenaMatchRepository matches,
                        ArenaMatchPlayerRepository matchPlayers, ArenaRoundRepository rounds,
                        ArenaRoundPlayerRepository roundPlayers, UserRepository users, ProfileService profiles,
                        TeamDrawer drawer, DataDragon dragon, ArenaAugments augments,
                        br.com.clubebolinha.bode.BodeService bode) {
        this.bode = bode;
        this.nights = nights;
        this.players = players;
        this.matches = matches;
        this.matchPlayers = matchPlayers;
        this.rounds = rounds;
        this.roundPlayers = roundPlayers;
        this.users = users;
        this.profiles = profiles;
        this.drawer = drawer;
        this.dragon = dragon;
        this.augments = augments;
    }

    @Transactional
    public Detail create(String username, List<Long> playerIds) {
        AppUser me = user(username);
        List<Long> ids = playerIds == null ? List.of() : playerIds;
        if (ids.size() < MIN_PLAYERS || ids.size() > MAX_PLAYERS || ids.stream().distinct().count() != ids.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Escolha de 4 a 16 jogadores diferentes.");
        }
        requireEligible(ids);
        ArenaNight night = nights.save(new ArenaNight(me.getId()));
        players.saveAll(ids.stream().map(u -> new ArenaPlayer(night.getId(), u, night.getCreatedAt())).toList());
        draw(night.getId(), ids, 1, night.getCreatedAt());
        return detail(night, me);
    }

    /** Sorteia os times de uma rodada com a lista dada (trios; quem sobrar fica no último time). */
    private void draw(Long nightId, List<Long> ids, int number, Instant at) {
        ArenaRound round = rounds.save(new ArenaRound(nightId, number, at));
        List<List<Long>> teams = drawer.drawTeams(ids);
        List<ArenaRoundPlayer> rows = new ArrayList<>();
        for (int t = 0; t < teams.size(); t++) {
            for (Long uid : teams.get(t)) {
                rows.add(new ArenaRoundPlayer(round.getId(), uid, t + 1, at));
            }
        }
        roundPlayers.saveAll(rows);
    }

    /** Sorteia a próxima rodada: só depois da partida da atual ser importada, ou de ela ser pulada. */
    @Transactional
    public Detail drawNext(String username, Long id) {
        AppUser me = user(username);
        ArenaNight night = find(id);
        requireOpen(night);
        requireMember(me, id, "sortear a próxima rodada");
        List<ArenaRound> all = rounds.findAllByNightIdOrderByNumberAsc(id);
        ArenaRound last = all.get(all.size() - 1);
        if (!resolved(last)) {
            throw new ApiException(HttpStatus.CONFLICT, BLOCKED);
        }
        List<Long> ids = currentRoster(id).stream().map(ArenaPlayer::getUserId).toList();
        if (ids.size() < MIN_PLAYERS || ids.size() > MAX_PLAYERS) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "A lista da noite precisa ter de 4 a 16 jogadores (agora " + ids.size() + ").");
        }
        draw(id, ids, last.getNumber() + 1, Instant.now());
        return detail(night, me);
    }

    /** O criador (ou admin) pula a rodada atual: a partida não aconteceu. */
    @Transactional
    public Detail skipRound(String username, Long id) {
        AppUser me = user(username);
        ArenaNight night = find(id);
        creatorOrAdmin(me, night, "pular a rodada");
        requireOpen(night);
        List<ArenaRound> all = rounds.findAllByNightIdOrderByNumberAsc(id);
        ArenaRound last = all.get(all.size() - 1);
        if (resolved(last)) {
            throw new ApiException(HttpStatus.CONFLICT, "Essa rodada já tem partida ou já foi pulada.");
        }
        last.skip();
        rounds.save(last);
        return detail(night, me);
    }

    /** Troca um jogador por outro no mesmo time da rodada atual. Não existe novo sorteio dentro da rodada. */
    @Transactional
    public Detail substitute(String username, Long id, Long leavingId, Long enteringId) {
        AppUser me = user(username);
        ArenaNight night = find(id);
        requireOpen(night);
        requireMember(me, id, "trocar jogador");
        List<ArenaRound> all = rounds.findAllByNightIdOrderByNumberAsc(id);
        ArenaRound round = all.get(all.size() - 1);
        if (resolved(round)) {
            throw new ApiException(HttpStatus.CONFLICT, "A partida dessa rodada já foi resolvida. Sorteie a próxima rodada.");
        }
        List<ArenaRoundPlayer> inRound = roundPlayers.findAllByRoundIdIn(List.of(round.getId()));
        ArenaRoundPlayer leaving = inRound.stream().filter(p -> p.isCurrent() && p.getUserId().equals(leavingId)).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Quem sai precisa estar na rodada agora."));
        if (enteringId == null || inRound.stream().anyMatch(p -> p.getUserId().equals(enteringId))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Esse jogador já esteve nessa rodada.");
        }
        requireEligible(List.of(enteringId));
        Instant now = Instant.now();
        leaving.leave(now);
        roundPlayers.save(leaving);
        roundPlayers.save(new ArenaRoundPlayer(round.getId(), enteringId, leaving.getTeam(), now));
        // a lista da noite acompanha a troca
        players.findAllByNightId(id).stream().filter(p -> p.isCurrent() && p.getUserId().equals(leavingId))
                .forEach(p -> {
                    p.leave(now);
                    players.save(p);
                });
        addToRoster(id, enteringId, now);
        return detail(night, me);
    }

    /** Entra na lista da noite (vale a partir do próximo sorteio). */
    @Transactional
    public Detail addPlayer(String username, Long id, Long userId) {
        AppUser me = user(username);
        ArenaNight night = find(id);
        requireOpen(night);
        requireMember(me, id, "mudar a lista");
        if (userId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Escolha quem entra.");
        }
        if (currentRoster(id).stream().anyMatch(p -> p.getUserId().equals(userId))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Esse jogador já está na lista da noite.");
        }
        if (currentRoster(id).size() >= MAX_PLAYERS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "A lista já tem 16 jogadores (o máximo de uma partida de Arena).");
        }
        requireEligible(List.of(userId));
        addToRoster(id, userId, Instant.now());
        return detail(night, me);
    }

    /** Sai da lista da noite (vale a partir do próximo sorteio; a rodada atual segue como está). */
    @Transactional
    public Detail removePlayer(String username, Long id, Long userId) {
        AppUser me = user(username);
        ArenaNight night = find(id);
        requireOpen(night);
        requireMember(me, id, "mudar a lista");
        ArenaPlayer p = currentRoster(id).stream().filter(x -> x.getUserId().equals(userId)).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Esse jogador não está na lista da noite."));
        p.leave(Instant.now());
        players.save(p);
        return detail(night, me);
    }

    private static final String BLOCKED = "Importe a partida da rodada atual (ou peça ao criador para pular a rodada) antes de sortear a próxima.";

    private boolean resolved(ArenaRound r) {
        return r.isSkipped() || matches.existsByRoundId(r.getId());
    }

    private List<ArenaPlayer> currentRoster(Long nightId) {
        return players.findAllByNightId(nightId).stream().filter(ArenaPlayer::isCurrent).toList();
    }

    private void addToRoster(Long nightId, Long userId, Instant at) {
        List<ArenaPlayer> all = players.findAllByNightId(nightId);
        ArenaPlayer existing = all.stream().filter(p -> p.getUserId().equals(userId)).findFirst().orElse(null);
        if (existing == null) {
            players.save(new ArenaPlayer(nightId, userId, at));
        } else if (!existing.isCurrent()) {
            existing.rejoin(at);
            players.save(existing);
        }
    }

    private void requireMember(AppUser me, Long nightId, String what) {
        boolean member = currentRoster(nightId).stream().anyMatch(p -> p.getUserId().equals(me.getId()));
        if (!member && !me.isAdmin()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Só quem joga a noite (ou um admin) pode " + what + ".");
        }
    }

    private void requireEligible(List<Long> ids) {
        Set<Long> eligible = profiles.players().stream().map(Player::userId).collect(Collectors.toSet());
        if (!eligible.containsAll(ids)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Todos precisam ter conta ativa e Riot ID vinculado.");
        }
    }

    @Transactional
    public Detail cancel(String username, Long id) {
        AppUser me = user(username);
        ArenaNight night = find(id);
        creatorOrAdmin(me, night, "cancelar");
        requireOpen(night);
        night.finish(ArenaNight.Status.CANCELADA, Instant.now());
        nights.save(night);
        return detail(night, me);
    }

    /** Admin apaga de vez uma noite que já acabou: os filhos saem antes do pai, numa transação só. */
    @Transactional
    public void delete(String username, Long id) {
        if (!user(username).isAdmin()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Só admin pode excluir uma noite.");
        }
        ArenaNight night = find(id);
        if (night.isOpen()) {
            throw new ApiException(HttpStatus.CONFLICT, "Cancele ou encerre antes de excluir.");
        }
        List<ArenaMatch> played = matches.findAllByNightIdOrderByStartedAtAsc(id);
        matchPlayers.deleteAllInBatch(matchPlayers.findAllByMatchIdIn(played.stream().map(ArenaMatch::getId).toList()));
        matches.deleteAllInBatch(played);
        List<ArenaRound> drawn = rounds.findAllByNightIdOrderByNumberAsc(id);
        roundPlayers.deleteAllInBatch(roundPlayers.findAllByRoundIdIn(drawn.stream().map(ArenaRound::getId).toList()));
        rounds.deleteAllInBatch(drawn);
        players.deleteAllInBatch(players.findAllByNightId(id));
        nights.delete(night);
    }

    /** Confere quem pode buscar partidas (jogador da noite ou admin) e que ela está aberta. */
    @Transactional(readOnly = true)
    public ArenaNight prepareFetch(String username, Long id) {
        AppUser me = user(username);
        ArenaNight night = find(id);
        requireOpen(night);
        requireMember(me, id, "buscar partidas");
        return night;
    }

    /** Confere quem pode fechar (criador ou admin) e que ela está aberta. */
    @Transactional(readOnly = true)
    public ArenaNight prepareClose(String username, Long id) {
        AppUser me = user(username);
        ArenaNight night = find(id);
        creatorOrAdmin(me, night, "fechar");
        requireOpen(night);
        return night;
    }

    @Transactional
    public void finish(Long id, ArenaNight.Status status, Instant at) {
        ArenaNight night = find(id);
        if (night.isOpen()) {
            night.finish(status, at);
            nights.save(night);
        }
    }

    @Transactional
    public void noteFetch(Long id, String note) {
        ArenaNight night = find(id);
        night.fetched(Instant.now(), note);
        nights.save(night);
    }

    @Transactional(readOnly = true)
    public List<ArenaNight> expired(Instant now) {
        return nights.findAllByStatusAndCreatedAtBefore(ArenaNight.Status.ABERTA, now.minus(MAX_OPEN));
    }

    @Transactional(readOnly = true)
    public ArenaNight night(Long id) {
        return find(id);
    }

    @Transactional(readOnly = true)
    public List<ArenaPlayer> roster(Long nightId) {
        return players.findAllByNightId(nightId);
    }

    @Transactional(readOnly = true)
    public boolean hasMatch(Long nightId, String matchId) {
        return matches.existsByNightIdAndMatchId(nightId, matchId);
    }

    /** Todos que já jogaram alguma rodada da noite (para reconhecer quem estava na partida). */
    @Transactional(readOnly = true)
    public List<ArenaRoundPlayer> roundPlayersOf(Long nightId) {
        List<Long> ids = rounds.findAllByNightIdOrderByNumberAsc(nightId).stream().map(ArenaRound::getId).toList();
        return ids.isEmpty() ? List.of() : roundPlayers.findAllByRoundIdIn(ids);
    }

    /**
     * Descobre a rodada de uma partida: pelo horário (depois do sorteio dela e antes do da próxima) e por jogadores
     * (2 ou mais da rodada). Devolve null se a rodada foi pulada, já tem partida ou tem poucos jogadores dela.
     */
    @Transactional(readOnly = true)
    public Long linkRound(Long nightId, Instant startedAt, Set<Long> userIds) {
        List<ArenaRound> all = rounds.findAllByNightIdOrderByNumberAsc(nightId);
        ArenaRound found = null;
        for (ArenaRound r : all) {
            if (!r.getDrawnAt().isAfter(startedAt)) {
                found = r;
            }
        }
        if (found == null || found.isSkipped() || matches.existsByRoundId(found.getId())) {
            return null;
        }
        long inRound = roundPlayers.findAllByRoundIdIn(List.of(found.getId())).stream()
                .filter(p -> userIds.contains(p.getUserId()) && p.wasIn(startedAt)).count();
        return inRound >= 2 ? found.getId() : null;
    }

    /** Grava a partida e as linhas dos jogadores da noite; repetida (mesmo matchId na noite) é ignorada. */
    @Transactional
    public boolean storeMatch(Long nightId, MatchDto m, Instant startedAt, List<Line> lines, Long roundId) {
        if (matches.existsByNightIdAndMatchId(nightId, m.metadata().matchId())) {
            return false;
        }
        Integer duration = m.info().gameDuration() == null ? null : (int) Math.min(Integer.MAX_VALUE, m.info().gameDuration());
        ArenaMatch saved = matches.saveAndFlush(new ArenaMatch(nightId, m.metadata().matchId(), startedAt, duration,
                m.info().queueId(), dragon.catalog().version(), roundId));
        List<ArenaMatchPlayer> rows = new ArrayList<>();
        for (Line l : lines) {
            ParticipantDto p = l.p();
            rows.add(new ArenaMatchPlayer(saved.getId(), l.userId(), p.playerSubteamId(), place(p),
                    p.championName() == null ? "?" : p.championName(), n(p.kills()), n(p.deaths()), n(p.assists()),
                    p.totalDamageDealtToChampions(), p.totalHeal(), p.totalHealsOnTeammates(),
                    p.totalDamageShieldedOnTeammates(),
                    ids(p.item0(), p.item1(), p.item2(), p.item3(), p.item4(), p.item5(), p.item6()),
                    ids(p.playerAugment1(), p.playerAugment2(), p.playerAugment3(), p.playerAugment4(), p.playerAugment5(),
                            p.playerAugment6())));
            profiles.applyMatchIcon(l.userId(), p.profileIcon());
        }
        matchPlayers.saveAll(rows);
        // vota quando há pelo menos 2 candidatos (quem não ficou em 1º)
        if (rows.stream().filter(r -> !Integer.valueOf(1).equals(r.getPlacement())).count() >= 2) {
            bode.openArena(saved.getId());
        }
        return true;
    }

    private static Integer place(ParticipantDto p) {
        return p.placement() != null && p.placement() > 0 ? p.placement() : p.subteamPlacement();
    }

    private static int n(Integer v) {
        return v == null ? 0 : v;
    }

    /** "3124,3006,,,,," : um campo por posição, vazio quando é 0 ou não veio. */
    static String ids(Integer... values) {
        StringBuilder sb = new StringBuilder();
        boolean any = false;
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            if (values[i] != null && values[i] > 0) {
                sb.append(values[i]);
                any = true;
            }
        }
        return any ? sb.toString() : null;
    }

    static List<Integer> decodeIds(String text, int size) {
        List<Integer> out = new ArrayList<>(size);
        String[] parts = text == null ? new String[0] : text.split(",", -1);
        for (int i = 0; i < size; i++) {
            Integer v = null;
            if (i < parts.length && !parts[i].isBlank()) {
                try {
                    v = Integer.parseInt(parts[i].trim());
                } catch (NumberFormatException e) {
                    v = null;
                }
            }
            out.add(v);
        }
        return out;
    }

    @Transactional(readOnly = true)
    public List<Summary> list() {
        List<ArenaNight> all = nights.findAll();
        List<Long> ids = all.stream().map(ArenaNight::getId).toList();
        Map<Long, List<ArenaPlayer>> byNight = players.findAllByNightIdIn(ids).stream()
                .collect(Collectors.groupingBy(ArenaPlayer::getNightId));
        Map<Long, Long> roundCount = rounds.findAllByNightIdIn(ids).stream()
                .collect(Collectors.groupingBy(ArenaRound::getNightId, Collectors.counting()));
        Map<Long, Long> matchCount = matches.findAllByNightIdIn(ids).stream()
                .collect(Collectors.groupingBy(ArenaMatch::getNightId, Collectors.counting()));
        Map<Long, AppUser> creators = usersById(all.stream().map(ArenaNight::getCreatorId).collect(Collectors.toSet()));
        return all.stream()
                .sorted(Comparator.comparing((ArenaNight s) -> !s.isOpen())
                        .thenComparing(ArenaNight::getCreatedAt, Comparator.reverseOrder()))
                .map(s -> {
                    List<ArenaPlayer> now = byNight.getOrDefault(s.getId(), List.of()).stream()
                            .filter(ArenaPlayer::isCurrent).toList();
                    return new Summary(s.getId(), s.getStatus().name(), creators.get(s.getCreatorId()).getUsername(),
                            s.getCreatedAt(), s.getClosedAt(), now.size(),
                            roundCount.getOrDefault(s.getId(), 0L).intValue(),
                            matchCount.getOrDefault(s.getId(), 0L).intValue());
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public Detail get(String username, Long id) {
        return detail(find(id), user(username));
    }

    private Detail detail(ArenaNight night, AppUser me) {
        List<ArenaPlayer> all = players.findAllByNightId(night.getId());
        List<ArenaRound> rs = rounds.findAllByNightIdOrderByNumberAsc(night.getId());
        List<ArenaRoundPlayer> rps = rs.isEmpty() ? List.of()
                : roundPlayers.findAllByRoundIdIn(rs.stream().map(ArenaRound::getId).toList());
        Set<Long> userIds = new java.util.HashSet<>();
        all.forEach(p -> userIds.add(p.getUserId()));
        rps.forEach(p -> userIds.add(p.getUserId()));
        Map<Long, Player> info = profiles.players().stream().collect(Collectors.toMap(Player::userId, Function.identity()));
        Map<Long, AppUser> names = usersById(userIds);
        List<ArenaPlayer> now = all.stream().filter(ArenaPlayer::isCurrent).toList();
        List<Member> roster = now.stream().map(p -> member(p.getUserId(), info, names)).toList();

        List<ArenaMatch> ms = matches.findAllByNightIdOrderByStartedAtAsc(night.getId());
        Map<Long, Integer> teamOf = new HashMap<>();
        Map<Long, ArenaRound> roundById = rs.stream().collect(Collectors.toMap(ArenaRound::getId, Function.identity()));
        for (ArenaMatch m : ms) {
            if (m.getRoundId() != null) {
                final ArenaMatch fm = m;
                rps.stream().filter(p -> p.getRoundId().equals(fm.getRoundId())).forEach(p -> teamOf.put(p.getUserId() * 1000 + fm.getRoundId(), p.getTeam()));
            }
        }
        Map<Long, List<ArenaMatchPlayer>> rows = matchPlayers.findAllByMatchIdIn(ms.stream().map(ArenaMatch::getId).toList())
                .stream().collect(Collectors.groupingBy(ArenaMatchPlayer::getMatchId));
        Map<Integer, ArenaAugments.Augment> catalog = augments.catalog();
        Map<Long, MatchView> viewByRound = new HashMap<>();
        List<MatchView> others = new ArrayList<>();
        for (ArenaMatch m : ms) {
            List<MatchPlayerView> pv = rows.getOrDefault(m.getId(), List.of()).stream()
                    .sorted(Comparator.comparing(ArenaMatchPlayer::getPlacement, Comparator.nullsLast(Comparator.naturalOrder())))
                    .map(r -> playerView(r, m.getRoundId() == null ? 0
                            : teamOf.getOrDefault(r.getUserId() * 1000 + m.getRoundId(), 0), info, names, catalog)).toList();
            MatchView mv = new MatchView(m.getMatchId(), m.getStartedAt(), m.getDurationSeconds(), m.getQueueId(),
                    m.getDdragonVersion(), pv, bode.forArenaMatch(m.getId(), me.getId()));
            if (m.getRoundId() != null && roundById.containsKey(m.getRoundId())) {
                viewByRound.put(m.getRoundId(), mv);
            } else {
                others.add(mv);
            }
        }

        List<RoundView> roundViews = new ArrayList<>();
        for (ArenaRound r : rs) {
            List<ArenaRoundPlayer> mine = rps.stream().filter(p -> p.getRoundId().equals(r.getId())).toList();
            Map<Integer, List<ArenaRoundPlayer>> byTeam = new java.util.TreeMap<>(mine.stream().filter(ArenaRoundPlayer::isCurrent)
                    .collect(Collectors.groupingBy(ArenaRoundPlayer::getTeam)));
            List<TeamView> teams = byTeam.entrySet().stream().map(e -> new TeamView(e.getKey(),
                    e.getValue().stream().map(p -> member(p.getUserId(), info, names)).toList())).toList();
            List<Change> changes = new ArrayList<>();
            for (ArenaRoundPlayer p : mine) {
                if (p.getLeftAt() != null) {
                    changes.add(new Change("SAIU", p.getUserId(), nameOf(p.getUserId(), info, names), p.getTeam(), p.getLeftAt()));
                }
                if (p.getJoinedAt().isAfter(r.getDrawnAt())) {
                    changes.add(new Change("ENTROU", p.getUserId(), nameOf(p.getUserId(), info, names), p.getTeam(), p.getJoinedAt()));
                }
            }
            changes.sort(Comparator.comparing(Change::at));
            MatchView mv = viewByRound.get(r.getId());
            String status = r.isSkipped() ? "PULADA" : mv != null ? "JOGADA" : "AGUARDANDO";
            roundViews.add(new RoundView(r.getNumber(), r.getDrawnAt(), status, teams, changes, mv));
        }

        AppUser creator = usersById(Set.of(night.getCreatorId())).get(night.getCreatorId());
        boolean open = night.isOpen();
        boolean owner = me.isAdmin() || night.getCreatorId().equals(me.getId());
        boolean member = me.isAdmin() || now.stream().anyMatch(p -> p.getUserId().equals(me.getId()));
        boolean lastResolved = !rs.isEmpty() && resolved(rs.get(rs.size() - 1));
        String block = null;
        if (open && !lastResolved) {
            block = BLOCKED;
        } else if (open && (now.size() < MIN_PLAYERS || now.size() > MAX_PLAYERS)) {
            block = "A lista da noite precisa ter de 4 a 16 jogadores (agora " + now.size() + ").";
        }
        return new Detail(night.getId(), night.getStatus().name(), night.getCreatorId(), creator.getUsername(),
                night.getCreatedAt(), night.getClosedAt(), night.getCreatedAt().plus(MAX_OPEN), night.getLastFetchedAt(),
                night.getLastFetchNote(), open && owner, open && owner, open && member && !lastResolved, open && member,
                open && member && block == null, open && owner && !lastResolved, open && member, block, roster,
                roundViews, others);
    }

    private Member member(Long userId, Map<Long, Player> info, Map<Long, AppUser> names) {
        Player pl = info.get(userId);
        return new Member(userId, nameOf(userId, info, names), pl == null ? null : pl.gameName(),
                pl == null ? null : pl.tagLine(), pl == null ? null : pl.profileIconId());
    }

    private MatchPlayerView playerView(ArenaMatchPlayer r, int team, Map<Long, Player> info,
                                       Map<Long, AppUser> names, Map<Integer, ArenaAugments.Augment> catalog) {
        String championId = dragon.resolveChampion(null, r.getChampion());
        String display = championId != null ? dragon.catalog().champions().getOrDefault(championId, r.getChampion())
                : r.getChampion();
        List<AugmentView> aug = new ArrayList<>();
        for (Integer a : decodeIds(r.getAugments(), 6)) {
            if (a == null) {
                aug.add(null);
                continue;
            }
            var found = catalog.get(a);
            aug.add(new AugmentView(a, found == null ? null : found.name(), found == null ? null : found.icon(),
                    found == null ? null : found.iconSmall(),
                    found == null ? null : found.rarity()));
        }
        return new MatchPlayerView(r.getUserId(), nameOf(r.getUserId(), info, names), team,
                r.getSubteamId(), r.getPlacement(), display, championId != null ? championId : r.getChampion(),
                r.getKills(), r.getDeaths(), r.getAssists(), r.getDamage(), r.getHealing(),
                decodeIds(r.getItems(), 7), aug);
    }

    private String nameOf(Long userId, Map<Long, Player> info, Map<Long, AppUser> names) {
        Player pl = info.get(userId);
        if (pl != null) {
            return pl.name();
        }
        AppUser u = names.get(userId);
        return u != null ? u.getUsername() : users.findById(userId).map(AppUser::getUsername).orElse("?");
    }

    private void creatorOrAdmin(AppUser me, ArenaNight night, String verb) {
        if (!me.isAdmin() && !night.getCreatorId().equals(me.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Só quem criou a noite ou um admin pode " + verb + ".");
        }
    }

    private void requireOpen(ArenaNight night) {
        if (!night.isOpen()) {
            throw new ApiException(HttpStatus.CONFLICT, "Essa noite já acabou.");
        }
    }

    private Map<Long, AppUser> usersById(Set<Long> ids) {
        return users.findAllById(ids).stream().collect(Collectors.toMap(AppUser::getId, Function.identity()));
    }

    private ArenaNight find(Long id) {
        return nights.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Noite não encontrada."));
    }

    private AppUser user(String username) {
        return users.findByUsername(username)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Sessão inválida."));
    }
}
