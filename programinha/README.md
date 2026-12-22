# Programinha do Clube do Bolinha

App pequeno que fica perto do relógio do Windows. Quando você joga uma partida de Mayhem, ele
acompanha o placar e, no fim, manda ao site sozinho e avisa **"Placar enviado"** (ou o erro).
Só lê o que o próprio League já mostra em `https://127.0.0.1:2999`; não mexe no jogo.

## Usar

1. No site, abra **Perfil** e gere a **chave do programinha** (`cbp_...`).
2. Abra `ClubeBolinhaPrograminha.exe`. Na primeira vez abre a janela de configuração:
   cole o **endereço do site** e a **chave**. (Depois: botão direito no ícone, **Configurar...**.)
3. Ícone **cinza** = sem partida Mayhem; **verde** = partida Mayhem em andamento.
4. Menu do ícone: **Iniciar com o Windows** liga/desliga a abertura automática.

A chave é guardada cifrada com o DPAPI do Windows (só o seu usuário abre) em
`%LOCALAPPDATA%\ClubeBolinhaPrograminha\config.json`. Nunca vai para log.

Se o envio falhar (sem internet, site fora do ar), o placar fica na pasta `fila` do mesmo diretório
e o app tenta de novo a cada minuto. Cada partida tem um código único, então reenviar não duplica o jogo.

## Gerar o `.exe`

Precisa do [.NET SDK](https://dotnet.microsoft.com/download) (versão LTS atual, 10). Na pasta `programinha/`:

```
dotnet publish src -c Release -o dist
```

Sai um `.exe` único e autossuficiente em `dist/ClubeBolinhaPrograminha.exe` (não precisa instalar o .NET
no PC de quem vai usar). A pasta `dist/` não vai para o git.

## Testes

```
dotnet test tests
```

Cobrem: detectar o fim de jogo (evento `GameEnd`) com uma captura real anonimizada, ignorar partidas
que não são Mayhem, não enviar duas vezes a mesma partida, o corpo enviado ao site, a validação do
certificado da porta 2999 e o cifrado da chave.

## Segurança

- A porta 2999 só é acessada em `127.0.0.1`, e o certificado dela é validado contra o certificado
  público da Riot (`src/riotgames.crt`, de `static.developer.riotgames.com/docs/lol/riotgames.pem`),
  embutido no `.exe`. O site usa a validação normal de certificado.
- O endereço do site precisa ser `https` (`http` só para `localhost`, em testes).
