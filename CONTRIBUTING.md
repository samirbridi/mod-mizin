# Como contribuir

Toda ajuda vale, mesmo sem programar.

## Testar numa box

É o que mais falta. Instale, use e abra uma issue "Testei numa box", tenha funcionado ou não. Antes de mandar fotos, confira se não aparece placa, endereço, senha de Wi-Fi ou número de série.

## Mandar código

1. Faça um fork e crie um branch.
2. Compile com `build.ps1` e teste no emulador ou numa box.
3. Abra um pull request dizendo **o que muda, em que aparelho testou e o que não testou**. O GitHub compila cada pedido sozinho.

O projeto é Java puro, sem Gradle nem bibliotecas. Os nomes e comentários estão em português; pode escrever em inglês se preferir.

### Regras que protegem a box das pessoas

- **Nada de escrever em `/system`** nem em outras partições do sistema.
- **Todo ajuste tem volta.** Se mudar algo fora do app, grave o valor de antes em `Desfaz.GUARDA`, para a remoção devolver.
- **Nada muda antes de "Ligar o MOD".**
- **O que não foi testado fica desligado** e a tela diz isso.
- **Velocidade e calor só com medição** no processador em questão. Os limites do SDM660 não valem para outro.
- **O acesso técnico fica fechado para a rede** por padrão.
- Não inclua firmware, apps ou arquivos da Carlinkit ou de outras empresas.

## Trazer o MOD para outra box ou multimídia

O começo é `Caixa.java`, que diz o que o aparelho é e o que já foi testado nele.

1. **Tem acesso?** O MOD precisa de um `adbd` que responda dentro da própria box, com root e sem pedir chave. Sem isso ele não liga.
2. **É Android 13, 14 ou 15?** O motor (`wm/ModWm.java`) usa partes internas do Android que mudam a cada versão, com as assinaturas em `stubs/`. Outra versão pede novas assinaturas e um teste completo da divisão; só depois mude `Caixa.divisao()`.
3. **Como ela liga?** `Arranque.java`, `Carrega.java` e o ajuste `persist.vendor.launcher.select` tratam do jeito que a ROM da Carlinkit abre a tela inicial. Outra marca deve ter o seu.
4. **Quais apps de fábrica existem?** Os nomes `com.suding.*`, `com.sd.*` e `com.carsyso.*` são das boxes Carlinkit.

## Testar no emulador

O emulador com Google Play não dá root e já ocupa a porta 5555. Por isso há uma variante de teste:

```powershell
powershell -ExecutionPolicy Bypass -File build.ps1 -Porta 5599 -OutApk saida\teste.apk
```

```powershell
python ferramentas\mod_adbd_emulador.py "$env:ANDROID_HOME\platform-tools\adb.exe" emulator-5554
```

O segundo comando faz o papel da box e precisa ficar aberto. Use um Android 13, 14 ou 15 (API 33 a 35) e `adb shell wm size 1920x984`. Numa imagem "Google APIs" (sem Play Store), `adb root` libera também o recuo da barra e o topo escondido; a velocidade só existe na box.
