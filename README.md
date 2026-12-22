<p align="center"><img src="frontend/public/logo-192.png" width="96" alt=""></p>

# Clube do Bolinha

Site para organizar as personalizadas de League of Legends de um grupo do Discord: sorteia os times, guarda o placar e monta o ranking do mês, com prêmio para quem foi bem e para quem foi muito mal.

![Página inicial com jogadores inventados e um sorteio de times](frontend/public/landing/share.jpg)

- **Séries de ARAM Mayhem:** sorteio 5v5 em MD1, MD3 ou MD5, com os mesmos times até o fim.
- **Programinha:** app de bandeja para Windows que lê o placar do jogo e manda ao site quando a partida acaba. É opcional: dá para lançar o jogo à mão.
- **Noites de Arena:** de 4 a 16 jogadores, times novos a cada rodada e resultado importado da API da Riot.
- **Ranking e prêmios do mês:** classificação, 15 prêmios e a votação do bode expiatório.
- **Aviso no Discord:** posta os times sorteados num canal, se você configurar um webhook.

## Rodar com a ajuda de uma IA

Cole este pedido num assistente de IA que consiga rodar comandos no seu computador (Claude Code, Codex, Cursor e parecidos):

```text
Clone https://github.com/olavomoreirap/clubebolinha-oss e rode o projeto no meu computador.

1. Leia o README.md inteiro antes de continuar.
2. Veja o que já tenho instalado e o que falta. Pergunte antes de instalar algo.
3. Siga o README para subir o banco, o back e o front.
4. Para senhas e chaves, me diga onde colar. Não peça no chat e não grave no git.
5. Explique para que servem o aviso no Discord e a chave da Riot e pergunte se quero configurar.
6. No fim, abra o site, confirme que o login funciona e me diga como desligar tudo.

Se algum passo falhar, mostre o erro e a causa antes de tentar outro caminho.
```

## O que tem aqui

| Pasta | Conteúdo |
|---|---|
| `backend/` | API em Java 25 e Spring Boot 4, com PostgreSQL, Flyway e Spring Security (JWT) |
| `frontend/` | React, Vite, TypeScript e Tailwind CSS. A landing estática fica em `public/landing/` |
| `programinha/` | App de bandeja em C# (.NET 10). Tem [README próprio](programinha/README.md) |

## Rodar no seu PC

Você precisa de JDK 25, Maven 3.9+, Node 22.12+ e Docker.

**1. Configure.** Copie o exemplo e abra o `.env`:

```bash
cp .env.example .env
```

Preencha estas três; o resto pode ficar como está:

- `DB_PASSWORD`: qualquer senha, só para o banco local.
- `JWT_SECRET`: pelo menos 32 caracteres aleatórios. `openssl rand -hex 32` gera um.
- `ADMIN_INITIAL_PASSWORD`: a senha provisória do primeiro admin. Use pelo menos 8 caracteres.

Use só letras e números nesses valores, para o shell não interpretar nenhum símbolo. Se a porta 5432 já estiver ocupada, troque-a em `DB_PORT` e em `DB_URL`.

**2. Suba o banco:**

```bash
docker compose up -d
```

**3. Suba o back.** Ele não lê o `.env` sozinho: carregue as variáveis no terminal antes. As tabelas são criadas na primeira subida.

```bash
cd backend
set -a; . ../.env; set +a
mvn spring-boot:run
```

No PowerShell:

```powershell
cd backend
Get-Content ../.env | Where-Object { $_ -match '^\w+=' } | ForEach-Object {
  $nome, $valor = $_ -split '=', 2
  Set-Item "env:$nome" $valor
}
mvn spring-boot:run
```

Quando `http://localhost:8080/api/health` responder `UP`, está pronto.

**4. Suba o front,** em outro terminal:

```bash
cd frontend
npm install
npm run dev
```

**5. Entre** em `http://localhost:5173` com o usuário `admin` e a senha provisória. O site pede uma senha nova no primeiro login. Depois, siga os [primeiros passos no site](#primeiros-passos-no-site).

A landing, em desenvolvimento, fica em `http://localhost:5173/landing/index.html`.

## Primeiros passos no site

**Para o admin: criar as contas dos amigos**

1. Abra **Admin** no menu e clique em **Nova conta**.
2. Escolha o usuário (3 a 30 letras, números, ponto, hífen ou sublinhado). A senha provisória já vem gerada.
3. Copie a senha **antes** de criar e mande o usuário e a senha para a pessoa, no privado.

Na mesma tela dá para redefinir uma senha esquecida (**Nova senha**), desativar uma conta, tornar alguém admin e preencher o ID do Discord de cada um.

**Para cada jogador: o primeiro acesso**

1. Entre com o usuário e a senha provisória.
2. Crie sua senha: pelo menos 8 caracteres, com maiúscula, minúscula, número e caractere especial.
3. Abra **Perfil** e vincule seu Riot ID, no formato `Nome#TAG`. **Sem ele você não entra em sorteio nenhum.**
4. Ainda no Perfil, marque **Aparecer no ranking** e salve, se quiser. Vem desligado.
5. Opcional: cadastre o ID do Discord para ser marcado no aviso de sorteio. Não é o seu @: é um número. No Discord, ligue o **Modo desenvolvedor** em **Configurações > Avançado**, clique com o botão direito no seu nome e escolha **Copiar ID do usuário**.

## Testes e build

```bash
cd backend && mvn verify         # usa H2 em memória, sem Docker
cd frontend && npm run build
```

## Variáveis de ambiente

| Variável | Padrão | Para quê |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/clubebolinha` | Conexão JDBC do back |
| `DB_DIRECT_URL` | igual a `DB_URL` | Conexão das migrations. Só é preciso se `DB_URL` passar por um pooler |
| `DB_USER` | `clubebolinha` | Usuário do banco |
| `DB_PASSWORD` | vazio | Senha do banco (obrigatória no Docker Compose) |
| `DB_NAME` / `DB_PORT` | `clubebolinha` / `5432` | Nome e porta do banco no Docker Compose |
| `SERVER_PORT` | `8080` | Porta do back. `PORT`, se existir, vale mais |
| `CORS_ORIGINS` | `http://localhost:5173` | Endereços do front liberados, separados por vírgula |
| `JWT_SECRET` | vazio (**obrigatório**) | Segredo que assina o login, com 32 caracteres ou mais |
| `JWT_TTL` | `12h` | Validade do login |
| `ADMIN_USERNAME` | `admin` | Usuário do primeiro admin. Só é criado se ainda não houver nenhum |
| `ADMIN_INITIAL_PASSWORD` | vazio | Senha provisória do primeiro admin |
| `LOGIN_MAX_FAILURES` / `LOGIN_LOCK_DURATION` | `5` / `15m` | Quantos erros seguidos travam o usuário, e por quanto tempo |
| `PUBLIC_URL` | `http://localhost:5173` | Endereço público do site. O back usa no link do Discord; o build do front, nas metas de compartilhamento |
| `DISCORD_WEBHOOK_URL` | vazio | Webhook do canal que recebe os sorteios. Vazio não posta |
| `RIOT_API_KEY` | vazio | Chave da Riot. Sem ela, vincular Riot ID e importar Arena não funcionam |
| `RIOT_REGIONAL_URL` | `https://americas.api.riotgames.com` | Servidor regional da API da Riot |
| `RIOT_TIMEOUT` / `RIOT_MAX_ATTEMPTS` | `10s` / `3` | Tempo limite e tentativas nas chamadas à Riot |
| `DDRAGON_ENABLED` / `DDRAGON_URL` / `DDRAGON_CACHE_TTL` | `true` / `https://ddragon.leagueoflegends.com` / `6h` | Nomes e ícones de campeões e itens |
| `CRON_SECRET` | vazio | Libera a tarefa diária em `/api/internal/daily`. Vazio recusa toda chamada |
| `VITE_API_PROXY` | `http://localhost:8080` | Para onde o `npm run dev` repassa `/api` |

Nenhum segredo vai para o repositório. O `.env` já está no `.gitignore`.

### Chave da Riot

Pegue uma em [developer.riotgames.com](https://developer.riotgames.com). A chave de desenvolvimento vence em 24 horas; para um site no ar, peça uma chave de produto à Riot.

### Aviso no Discord

1. No canal do Discord, abra **Editar canal > Integrações > Webhooks** e crie um webhook.
2. Copie o endereço, que começa com `https://discord.com/api/webhooks/`, para `DISCORD_WEBHOOK_URL`.
3. Ponha o endereço do seu site em `PUBLIC_URL` e reinicie o back.

O site passa a postar os times a cada sorteio de série ou de Arena. Para o aviso marcar as pessoas, cada uma preenche o ID do Discord no próprio perfil. Quem tem o endereço do webhook consegue postar no canal, então trate-o como senha.

## Publicar

O `vercel.json` põe o front e o back (pelo `backend/Dockerfile`) num projeto só da Vercel, com um PostgreSQL externo. As migrations rodam quando o back sobe. Defina na Vercel pelo menos:

`DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET`, `CRON_SECRET`, `ADMIN_USERNAME`, `ADMIN_INITIAL_PASSWORD`, `PUBLIC_URL`, `RIOT_API_KEY` e `PORT` (`8080`).

O cron configurado lá chama a tarefa diária, que encerra noites de Arena vencidas e atualiza ícones de perfil.

## Licença

A licença [MIT](LICENSE) vale para o código do projeto, **não para as artes da Riot nem para o logo** (veja abaixo). Partes de terceiros seguem as licenças delas:

| Parte | Licença |
|---|---|
| Tema e ícones Loopo, da Ingot UI (`frontend/src/components/ingot`, `frontend/src/styles/ingot`) | [MIT](frontend/src/components/ingot/LICENSE) |
| Componentes recriados do EaseUI e do beUI (`frontend/src/components/ui`) | [MIT](frontend/src/components/ui/LICENSES.md) |
| Ícones do Lucide usados na interface | [ISC e MIT](frontend/src/components/ui/LUCIDE-LICENSE.txt) |
| Base de CSS e JS da landing, do taste-skill (`frontend/public/landing/assets`) | [MIT](frontend/public/landing/assets/LICENSE) |
| Fontes Geist e Geist Mono | [OFL 1.1](frontend/public/landing/marca/Geist-LICENSE.txt) |

### O que a MIT não cobre

Estes arquivos pertencem aos respectivos donos. Estar neste repositório não dá permissão para reutilizá-los:

- **Artes da Riot Games:** os ícones de campeões, itens e perfis em `frontend/public/landing/img` e os que aparecem em `frontend/public/landing/share.jpg`. O app também busca esses ícones no Data Dragon enquanto roda.
- **Logo do Clube do Bolinha:** os arquivos em `assets`, `frontend/public` (`logo-*.png`, `favicon-32.png` e `apple-touch-icon.png`) e `frontend/public/landing/marca` (`logo-*.webp` e `favicon-32.png`), além do logo que aparece em `share.jpg`. O personagem Bolinha pertence aos donos dos direitos dele.

Se for usar o projeto no seu grupo, troque o logo e confira as regras da Riot para uso das artes.

O arquivo `programinha/src/riotgames.crt` é o certificado público que a Riot distribui para validar a API local do jogo.

## Aviso legal

Clube do Bolinha não é afiliado à Riot Games, não é endossado por ela e não reflete as opiniões da Riot Games nem de quem produz ou administra as propriedades da Riot. Riot Games, League of Legends e todas as propriedades associadas são marcas ou marcas registradas da Riot Games, Inc.
