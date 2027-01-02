# Como funciona por dentro

## As duas partes

1. **O app** (`com.modmizin`): tela inicial, barra lateral, Central e abertura. É um app comum.
2. **O motor** (`com.modmizin.wm.ModWm`): organiza as janelas. É o mesmo APK, iniciado fora do app com `app_process`, como root. Conversa com o app só pela entrada e saída padrão; quando o app fecha, ele sai.

## O acesso

Nas boxes Carlinkit analisadas, o `adbd` roda como root e não pede chave. O app fala com ele por dentro da box (`127.0.0.1:5555`, em `AdbLocal.java`). `Motor.religaAdb` tenta, nesta ordem:

1. ligar o `adbd` ouvindo só o lado de dentro (`service.adb.listen_addrs=tcp:localhost:5555`);
2. se não pegar, usar `service.adb.tcp.port=5555`, com uma regra de `iptables` que barra o que vem da rede.

Nada disso sobrevive a um reinício; é refeito a cada partida. Durante a instalação, se não houver acesso em 40 segundos, o app desiste e a box fica como estava.

> **Segurança:** quem alcança essa porta controla a box, sem senha. A chave **Acesso técnico** da Central abre a porta para a rede e vem desligada. Use só durante uma manutenção, em rede de confiança.

## O que muda na box

| Mudança | Como volta |
|---|---|
| Tela inicial padrão | Ao remover |
| Janelas livres e apps redimensionáveis (`settings global`) | Valor de antes |
| Cada app passa a enxergar só o espaço dele (`ALWAYS_SANDBOX_DISPLAY_APIS`, do próprio Android), para os de vídeo não passarem da borda | `am compat reset`, app por app |
| Espaço para a barra, topo de 1 px e botões das janelas (ajustes de recurso) | Desativados |
| Bolinha flutuante de fábrica (`com.sd.ball`) desativada | Reativada |
| `persist.vendor.launcher.select`, `captive_portal_mode` e modo noturno | Valor de antes |

Os valores de antes ficam em `/data/local/tmp/modmizin.antes`, e a lista de apps, em `modmizin.apps` (`wm/Desfaz.java`). O botão **Remover o MOD** desinstala primeiro e devolve depois. Numa desinstalação comum, o motor percebe que o app sumiu e faz o mesmo. A partição do sistema nunca é alterada.

## Tamanho

Os apps usam a densidade normal da box. As telas e a barra do MOD têm escala própria (`Tela.escala`), calculada pela tela real. Até a 0.5 o MOD reduzia a densidade da box inteira; ao atualizar, ele devolve o valor de antes.

## Apps de TV

Apps feitos para TV ignoram o toque durante o vídeo e só obedecem a teclas de controle remoto. Quando um deles está à vista, a barra ganha o botão **Controle da TV** (`Controle`), e o motor entrega a tecla ao app certo mesmo que o último toque tenha sido no app ao lado.

Um toque no vídeo também abre o controle (`wm/Toque`). O motor observa o toque sem segurá-lo, só enquanto há um app de TV à vista, e lê a estrutura da tela do app (o mesmo que `dumpsys activity`) para saber se o vídeo ocupa o espaço todo e se o dedo não caiu num botão. Nada disso é guardado nem sai da box. Depende de um acesso que nem toda box dá (`MONITOR_INPUT`); sem ele, fica só o botão da barra.

## Velocidade

Só no **SDM660**, onde foi medido. Nos outros o app não mexe na CPU. São dois perfis, na Central:

- **Frio**, o padrão: limite de calor da placa em 50 °C, como de fábrica.
- **Rápido:** o limite sobe para 65 °C, então **a box trabalha mais quente**. O teto cai de 1,96 para 1,75 GHz com a placa em 62 °C ou o chip em 88 °C, e o perfil volta a Frio sozinho se a box cair.

Nos dois, os núcleos rápidos ficam travados em até 1,96 GHz: perto de 2,2 GHz a box do autor reiniciou. Tudo é escrito em `/sys` e volta ao de fábrica a cada boot. O controle de calor do kernel continua ligado, com esses limites.

## Preparação dos apps

O Android transforma o código dos apps em código de máquina quando o aparelho está carregando e parado. A box nunca se declara carregando, então os apps instalados ficam na forma mais lenta. `Otimiza` faz esse pedido: quatro minutos depois de ligar, um app por minuto, só com a placa abaixo de 58 °C, `cmd package compile -m speed-profile` (ou `speed`, se o app ainda não tem registro de uso). A projeção do celular e os programas de fábrica ficam de fora. Cada app preparado é anotado em `/data/local/tmp/modmizin.apps`, e a remoção do MOD roda o `--reset` correspondente.

## Permissões

| Permissão | Para quê |
|---|---|
| Ver os apps instalados | Montar a lista e os atalhos |
| Aparecer sobre outros apps | Barra lateral e tela de abertura |
| Acesso ao uso | Saber qual app está na frente |
| Acesso às notificações | O Android só mostra a música em reprodução a quem tem esse acesso. O app não lê nem guarda notificações |
| Internet e estado da rede | Falar com o `adbd` da própria box, mostrar o sinal e, se você ligar, buscar a temperatura |
| Início automático | Abrir junto com a box |

O MOD não tem servidor, anúncio nem coleta de dados. Se você ligar **Temperatura na barra**, a box envia a posição arredondada (uns 10 km) ao [Open-Meteo.com](https://open-meteo.com/en/terms), a cada 15 minutos, para saber a temperatura. Vem desligada.

## Onde está cada coisa

| Arquivo | Papel |
|---|---|
| `PrimeiroUso` | Aviso, os três passos e "Ligar o MOD" |
| `MainActivity`, `Sobre` | Início, Apps, Central e Aparência |
| `Lateral`, `Espelho`, `Sinais` | Barra lateral, Wi-Fi e sinal |
| `Paineis` | Divisão de dois ou três apps |
| `Controle` | Controle de TV na tela |
| `Motor`, `AdbLocal`, `wm/ModWm`, `wm/Toque` | Acesso, motor de janelas e toque no vídeo |
| `wm/Desfaz` | Guarda e devolve os ajustes |
| `Arranque`, `Carrega`, `Carregamento` | Partida e tela de abertura |
| `Caixa` | O que a box é e o que já foi testado |
| `Desempenho` | Velocidade e calor |
| `Desenho`, `Foto`, `Marca`, `Luz`, `Tela` | Fundos, logo, dia e noite, escala e encaixe dos apps |
| `Clima` | Temperatura do lugar, pelo Open-Meteo.com |
| `Rede` | Reabre o Waze que nasceu sem internet |
| `stubs/` | Assinaturas internas do Android 13, 14 e 15: compilam, mas não entram no APK |
