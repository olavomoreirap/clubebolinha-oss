# Programinha do Clube do Bolinha

App pequeno que fica perto do relógio do Windows. Quando você joga uma partida de Mayhem, ele
acompanha o placar e, no fim, manda ao site sozinho e avisa **"Placar enviado"** (ou o erro).
Se o jogo fechar antes de o app ver o fim, ele pergunta **"Quem ganhou?"**.
Só lê o que o próprio League já mostra em `https://127.0.0.1:2999`; não mexe no jogo.

## Usar

1. No site, abra **Perfil** e gere a **chave do programinha** (`cbp_...`).
2. Abra `ClubeBolinhaPrograminha.exe`. Na primeira vez abre a janela de configuração:
   cole o **endereço do site** e a **chave**. (Depois: botão direito no ícone, **Configurar...**.)
3. Ícone **cinza** = sem partida Mayhem; **verde** = partida Mayhem em andamento.
4. Menu do ícone: **Iniciar com o Windows** liga/desliga a abertura automática.

A chave é guardada cifrada com o DPAPI do Windows (só o seu usuário abre) em
`%LOCALAPPDATA%\ClubeBolinhaPrograminha\config.json`. Nunca vai para log.

Durante a partida o app lê o jogo a cada 1 s (sem partida, a cada 5 s).

### Fim da partida que o app não viu

Se o jogo sumir sem avisar o fim, a última leitura fica na pasta `pendentes`. Se a mesma partida
voltar (reconexão), ela segue normalmente. Se não voltar em 2 minutos, ou se começar outra, abre uma
janela no canto da tela, sem tirar o foco: **Ganhamos**, **Perdemos** ou **Descartar**. Fechar no X
não descarta: a partida continua no menu do ícone.

### Envio

O placar é gravado na pasta `fila` antes do envio e só sai de lá quando o site confirma. Se falhar,
o app tenta de novo a cada minuto e mostra o motivo que o site deu (avisa de novo só se o motivo
mudar). O menu do ícone mostra quantos placares estão pendentes e o último motivo. Placar recusado de
vez (formato inválido) vai para a pasta `recusados`. Cada partida tem um código único, então reenviar
não duplica o jogo.

### Site acordado e log

Durante a partida o app chama `/api/health` do site a cada 2 minutos, sem a chave, porque o back na
Vercel desliga após 5 minutos sem tráfego. Continua até a fila esvaziar, no máximo 10 minutos depois
do fim. O que aconteceu fica em `log.txt` (até 1 MB, mais um `log.1.txt` anterior), sem a chave e
sem o placar.

## Gerar o `.exe`

Precisa do [.NET SDK](https://dotnet.microsoft.com/download) (versão LTS atual, 10). Na pasta `programinha/`:

```
dotnet publish src -c Release -o dist
```

Sai um `.exe` único e autossuficiente em `dist/ClubeBolinhaPrograminha.exe` (não precisa instalar o .NET
no PC de quem vai usar). A pasta `dist/` não vai para o git.

Para trocar de versão: botão direito no ícone, **Sair**; copie o `.exe` novo por cima do antigo (no
mesmo lugar, assim o "Iniciar com o Windows" continua valendo) e abra. Endereço e chave não mudam.

## Testes

```
dotnet test tests
```

Cobrem: detectar o fim de jogo (evento `GameEnd`) com uma captura real anonimizada, ignorar partidas
que não são Mayhem, não enviar duas vezes a mesma partida, o corpo enviado ao site, a validação do
certificado da porta 2999, o cifrado da chave, o fim não visto, a reconexão, a fila, o motivo do
erro, o ping e o log. Usam um site falso em `localhost` e uma pasta temporária.

## Segurança

- A porta 2999 só é acessada em `127.0.0.1`, e o certificado dela é validado contra o certificado
  público da Riot (`src/riotgames.crt`, de `static.developer.riotgames.com/docs/lol/riotgames.pem`),
  embutido no `.exe`. O site usa a validação normal de certificado.
- O endereço do site precisa ser `https` (`http` só para `localhost`, em testes).
