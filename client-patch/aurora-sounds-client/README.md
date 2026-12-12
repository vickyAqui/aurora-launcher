# Aurora Sounds Client

Mod cliente Forge 1.20.1 para o fluxo novo de sons da Aurora.

## O que faz

- Recebe os `.ogg` da host pelo canal `aurora_mortis:sounds`.
- Guarda os bytes **somente em memória**; não grava arquivo no cliente.
- Toca direto no OpenAL com STB Vorbis, sem resource pack, sem `sounds.json` e sem registrar sound event.
- Respeita o volume `master` e o pitch enviados pelo comando.
- Aceita também `/playsound aurora_mortis:<id> master @a` e `/stopsound @a master aurora_mortis:<id>`:
  o mod intercepta o pacote no cliente e usa o mesmo áudio em memória.
- Música do Domínio de Realidade (script `aurora_dominio_musica.js` do
  servidor): a faixa é um **som que já existe num mod do pack**
  (`namespace:path`, ex. `aurora_mortis_lib:temaestacao`) — nenhum `.ogg` é
  enviado pela host. Via `aurora_mortis:dominio_musica_tocar/<ns>/<path>` o
  cliente lê o `.ogg` de dentro do jar do mod (resolvendo o `sounds.json`
  dele quando o arquivo tem outro nome) e toca em **loop**, com
  pausa/retomada sem reiniciar e volume por faixa
  (`dominio_musica_pausar`, `dominio_musica_continuar`,
  `dominio_musica_parar`, `dominio_musica_volume<0-100>`). Sem `.ogg`
  mapeável, o pacote não é interceptado e o vanilla toca o som uma vez.
  Um novo `/playsound` da faixa pausada retoma, enquanto ela toca só ajusta
  o volume, e `/stopsound` de faixa em loop apenas pausa. Sons de outros
  mods fora da faixa de domínio seguem pelo SoundManager vanilla, intactos.
- Não mexe em `SoundEngine`/`SoundManager`; o único mixin é no recebimento de pacotes,
  com nome de classe exclusivo, evitando conflito com outros mods de som.

## Instalação

Coloque `aurora_sounds_client-1.0.0.jar` na pasta `mods` do modpack.

Essa é a **única** atualização de modpack necessária. Depois dela, novos áudios entram
pelo painel, sem restart e sem relançar o modpack.

## Protocolo

Mensagens recebidas do plugin:

- `0` MANIFEST: lista `id`, tamanho e SHA-1.
- `1` CHUNK: pedaço de 64 KB do `.ogg`.
- `2` PLAY: toca o ID.
- `3` STOP: para o ID.
- `4` REMOVE: remove o ID da memória.

## Build

```powershell
$env:JAVA_HOME = 'C:\Users\galax\AppData\Local\Temp\opencode\jdk17\jdk-17.0.21+9'
.\gradlew.bat build --no-daemon
```

O JAR pronto também está commitado nesta pasta para facilitar a instalação.
