# Proteção do ciclo de vida do LibretroDroid

Correção de 2026-09-23 para a corrida entre `GLRetroView.onDestroy()` e chamadas JNI,
incluindo `retro_run` do FBNeo. `GLSurfaceView.onPause()` tem timeout de 500 ms;
retornar dele não garante que o frame terminou.

- `core-lifecycle.patch`: alteração de `GLRetroView.kt` sobre o checkout local
  `../LibretroDroid-patched` anterior à correção.
- `CoreWorkGuard.kt`: conta chamadas em andamento e adia a destruição até a última
  terminar. Não mantém o monitor preso durante execução nativa nem espera pela GLThread.
- `../../tests/native/CoreWorkGuardTest.kt`: sete testes JUnit, incluindo um frame
  bloqueado durante o encerramento, chamadas sobrepostas e destruição concorrente.
- `../../tests/native/test-core-work-guard.ps1`: compila e executa esses testes
  diretamente contra `classes.jar` extraído do AAR consumido pelo app. Não precisa
  do checkout externo nem de ROMs; usa JDK e dependências do cache Gradle local.
- `update-lifecycle-aar.py`: atualiza somente as classes `GLRetroView` e
  `CoreWorkGuard` no AAR. Verifica que recursos, manifesto, outras classes e todas
  as bibliotecas nativas continuam idênticos. Requer Python 3.

O checkout-fonte local também recebeu a correção. Estes arquivos a preservam neste
repositório, que consome `libs/libretrodroid-patched.aar`, sem depender de um commit
no checkout externo. O core FBNeo não foi substituído.

## Validar o AAR empacotado

Na raiz do Lemuroid:

```powershell
./tests/native/test-core-work-guard.ps1
```

O runner não recompila `CoreWorkGuard.kt`: os sete testes exercitam a classe que
será distribuída no AAR. Os logs JUnit e o disassembly do renderer ficam em
`tmp/core-work-guard-test`. O disassembly permite conferir também a integração
`begin` / `step` / `end` (normal e excepcional), além do contador isolado.

## Reproduzir a compilação

Na raiz do Lemuroid, com Java/Android SDK e dependências Gradle configurados:

```powershell
$sourceRoot = '../LibretroDroid-patched'
# Apenas em um checkout que ainda não recebeu esta correção:
git -C $sourceRoot apply --check "$PWD/libs/libretrodroid-patches/core-lifecycle.patch"
git -C $sourceRoot apply "$PWD/libs/libretrodroid-patches/core-lifecycle.patch"
Copy-Item libs/libretrodroid-patches/CoreWorkGuard.kt "$sourceRoot/libretrodroid/src/main/java/com/swordfish/libretrodroid/"

$testPath = "$sourceRoot/libretrodroid/src/test/java/com/swordfish/libretrodroid"
New-Item -ItemType Directory -Force $testPath
Copy-Item tests/native/CoreWorkGuardTest.kt $testPath
& "$sourceRoot/gradlew.bat" -p $sourceRoot :libretrodroid:testReleaseUnitTest --tests com.swordfish.libretrodroid.CoreWorkGuardTest --console=plain

python libs/libretrodroid-patches/update-lifecycle-aar.py --aar libs/libretrodroid-patched.aar --classes-directory "$sourceRoot/libretrodroid/build/tmp/kotlin-classes/release" --output "$sourceRoot/libretrodroid/build/lifecycle-patched.aar"
# Só substituir após o script terminar com sucesso:
Copy-Item "$sourceRoot/libretrodroid/build/lifecycle-patched.aar" libs/libretrodroid-patched.aar
./gradlew.bat :lemuroid-app:assembleFreeBundleDebug --console=plain
```

Os testes são de JVM e não precisam de ROMs. Ainda é necessário testar a jogabilidade
de KOF '97 e Real Bout Fatal Fury Special, incluindo pausa/retomada e saída durante
frames lentos, em aparelho arm64. Os testes de concorrência não substituem essa validação.

# Ritmo de quadros com painel de taxa variável (`fpssync-vsync-real.patch`)

Correção de 2026-10-29 para `docs/bugs/open/2026-10-23-pokemon-ds-roda-acelerado-com-acelerar-desligado-moto-g86.md`.
O `FPSSync` escolhia o modo vsync (um `retro_run` por `onDrawFrame`) pela taxa do painel lida uma vez na criação.
Painel que sobe para 90/120 Hz depois (boost de toque do MediaTek no Moto G86) acelerava o jogo junto. Agora o modo
vsync mede a taxa real de chamadas em janelas de 60 e, acima de 1,2x a taxa do conteúdo, passa para o ritmo por
relógio, que já existia, até o fim da sessão.

Somente os `jni/*/liblibretrodroid.so` do AAR foram trocados (`classes.jar` e o resto idênticos). Os campos novos
ficam no fim da classe, para o teste também rodar contra o `.so` antigo (controle negativo):

```powershell
git -C ../LibretroDroid-patched apply "$PWD/libs/libretrodroid-patches/fpssync-vsync-real.patch"
./tests/native/test-fpssync-vsync.ps1 -Serial <aparelho arm64>      # ou -Abi x86_64 no AVD
```

# Troca de ritmo no meio do jogo (`fpssync-troca-de-ritmo.patch`)

Correção de 2026-12-29 para `2026-12-29-dos-congela-quando-o-jogo-troca-o-modo-de-video` (em `docs/bugs/`; a pasta muda
com o estado). Aplicar depois de `fpssync-vsync-real.patch`. Quando o núcleo muda o ritmo
(`RETRO_ENVIRONMENT_SET_SYSTEM_AV_INFO`), `LibretroDroid::step` troca o `FPSSync` entre `advanceFrames()` e `wait()`. O
novo nasce sem quadro agendado (`lastFrame == MIN_TIME`), e esperar até essa hora estourava a conta e virava uma espera
de 292 anos. Agora `wait()` volta na hora; o quadro seguinte já sai no ritmo novo.

Só os quatro `jni/*/liblibretrodroid.so` do AAR foram trocados. Não precisa do Gradle: com o checkout já configurado, o
`ninja` recompila só `fpssync.cpp`, e o `llvm-strip` dá o mesmo arquivo que o Gradle empacota (conferido com o `.so`
anterior, byte a byte):

```powershell
$ld = '../LibretroDroid-patched/libretrodroid'; $sdk = 'D:/DevCaches/Android/Sdk'
git -C ../LibretroDroid-patched apply "$PWD/libs/libretrodroid-patches/fpssync-troca-de-ritmo.patch"
foreach ($abi in 'arm64-v8a','armeabi-v7a','x86','x86_64') {
  & "$sdk/cmake/3.22.1/bin/ninja.exe" -C "$ld/.cxx/RelWithDebInfo/2o3g5l56/$abi"
  & "$sdk/ndk/29.0.14206865/toolchains/llvm/prebuilt/windows-x86_64/bin/llvm-strip.exe" --strip-unneeded -o "<saida>/$abi.so" `
    "$ld/build/intermediates/cxx/RelWithDebInfo/2o3g5l56/obj/$abi/liblibretrodroid.so"
}
```

O mesmo `tests/native/test-fpssync-vsync.ps1` cobre a troca. Contra o AAR anterior, quatro casos falham com
`wait() did not return`. Ele mede cadência: rodar com a máquina folgada, senão até os casos antigos falham.

# Som dos núcleos que entregam uma amostra por vez (`audio-amostra-avulsa.patch`)

Correção de 2026-12-29 para `2026-12-29-atari-st-nao-abre-falta-tos-img` (em `docs/bugs/`; a pasta muda com o estado).
Aplicar depois dos dois de `fpssync`. `callback_audio_sample` só escrevia uma linha no log e descartava a amostra. O
Hatari (Atari ST) só tem essa saída de som, e outros núcleos também a usam (lista e medição no documento do bug).
Agora as amostras são juntadas em blocos e escritas pelo mesmo caminho da entrega em lote; o que sobra é escrito no fim
de cada `retro_run`, e um lote que chegue no meio espera as avulsas anteriores, para manter a ordem.

`Audio::write` passou a voltar na hora quando a saída de som não abriu (`fifoBuffer` nulo). Antes derrubava o jogo, e
esses núcleos passam por ali pela primeira vez.

Só os quatro `jni/*/liblibretrodroid.so` do AAR foram trocados, com a mesma receita de `ninja` + `llvm-strip` da seção
anterior. Os campos novos ficam no fim da classe, para o teste também rodar contra o `.so` antigo (controle negativo):

```powershell
git -C ../LibretroDroid-patched apply "$PWD/libs/libretrodroid-patches/audio-amostra-avulsa.patch"
./tests/native/test-audio-sample.ps1 -Serial <aparelho arm64>      # ou -Abi x86_64 no AVD
```

Contra o AAR anterior, só o controle (entrega em lote) passa, e o último caso cai com `Segmentation fault`.
