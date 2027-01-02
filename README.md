# MOD Mizin

Tela inicial de carro para boxes **Carlinkit com Android 13, 14 ou 15**: barra lateral fixa, até três apps na mesma tela, modo dia e noite, fundos e tela de abertura.

[![Passeio em vídeo pelo MOD Mizin](docs/videos/passeio.jpg)](https://carlinkitmod.pages.dev/)

**[Site com vídeos e telas](https://carlinkitmod.pages.dev/)** · Vídeos para baixar: [passeio pelo painel](docs/videos/mod-mizin-passeio.mp4) e [primeira vez](docs/videos/mod-mizin-primeira-vez.mp4) · [Todas as telas](docs/TELAS.md)

> **Feito por hobby.** Não é um produto da Carlinkit nem tem autorização dela.
>
> **Use por sua conta e risco.** O autor e os colaboradores não se responsabilizam por nenhum dano ao equipamento, perda de dados ou de garantia.

## Situação: versão de teste

A v0.8.0 foi testada **só em emulador**, com Android 13, 14 e 15. O mesmo motor de janelas roda na box do autor (SC218, SDM660) numa versão particular, mas este app ainda não foi instalado numa box de fábrica. Se você testar, [conte como foi](../../issues/new/choose): é o que mais ajuda agora.

| Box | Situação |
|---|---|
| SDM660, Android 13 | Falta a instalação limpa numa box |
| SM6225, Android 13 | Deve funcionar; falta testar. "Mais velocidade" fica desligado |
| Android 14 e 15 | **Experimental:** passou no emulador; falta testar numa box |
| Outros processadores | O app tenta; se a box não liberar o acesso, nada muda |
| Android 11, 12, 16 ou mais novo | Ainda não. O app avisa e não altera nada |

## O que faz

- **Tela inicial** com relógio, destino, música e atalhos para abrir dois ou três apps juntos.
- **Barra lateral** sempre à mão, com os seus apps, Voltar, Início, divisão e Central.
- **Até três apps na mesma tela.** O toque na tela é sempre do app. O ícone de um app menor na barra lateral troca os dois de lugar; o do maior, ou dois toques em qualquer um, abre em tela cheia. Arraste a divisória para mudar o tamanho.
- **Apps no tamanho normal da box.** Só a tela inicial e a barra lateral são menores.
- **Apps mais rápidos para abrir.** O MOD termina a preparação dos apps que a box nunca faz sozinha.
- **Controle de TV na tela**, com um toque no vídeo, para apps que só obedecem a controle remoto: pausar, avançar, legenda e idioma.
- **Tipo de rede e temperatura** na barra. A temperatura é opcional, com dados do [Open-Meteo.com](https://open-meteo.com/) (CC BY 4.0).
- **Dia e noite** pela altura do sol, ou fixo.
- **Dez fundos**, contando uma foto sua, e **tela de abertura** com o que falta para a box ficar pronta.
- **Remoção limpa:** guarda como a box estava e devolve ao sair. O sistema original não é alterado.

## Instalar

Baixe o `ModMizin.apk` em [Releases](../../releases) e siga o [guia de instalação](INSTALAR.md).

## Compilar

No Windows, com [JDK 17](https://adoptium.net/temurin/releases/?version=17), [SDK do Android](https://developer.android.com/studio#command-line-tools-only) e Python 3. Defina `JAVA_HOME` e `ANDROID_HOME` e rode no PowerShell:

```powershell
sdkmanager "platforms;android-33" "build-tools;33.0.2"
```

```powershell
powershell -ExecutionPolicy Bypass -File build.ps1
```

O APK sai em `saida\ModMizin.apk`, assinado com uma chave de teste criada na hora. Ele não atualiza a versão oficial, que usa outra chave: remova uma antes de instalar a outra.

## Entender e participar

- [Como funciona por dentro](docs/COMO_FUNCIONA.md)
- [Como contribuir](CONTRIBUTING.md), inclusive para trazer o MOD a outra box ou multimídia
- [O que mudou em cada versão](CHANGELOG.md)

## Licença

O código é livre, sob a [GPL-3.0](LICENSE): pode usar, mudar e distribuir, desde que a sua versão também tenha o código aberto. **As fotos dos fundos não entram nessa licença:** veja [FOTOS.md](FOTOS.md).

Carlinkit, Android, CarPlay e as demais marcas são dos seus donos e aparecem só para dizer com o que o MOD funciona.

---

**In English:** unofficial, hobby-made car launcher for Carlinkit boxes on Android 13, 14 or 15 (side rail, up to three apps on screen, day/night, boot screen). Tested in the emulator only so far. Not affiliated with or authorized by Carlinkit; use at your own risk. Issues and pull requests in English are welcome.
