# MOD Mizin (não oficial): como instalar

Tela inicial de carro, barra lateral, até 3 apps na mesma tela e tela de abertura para boxes Carlinkit com Android 13, 14 ou 15.
Feito por hobby, só para boxes Carlinkit. Não é um produto da Carlinkit nem tem autorização dela.

**Versão de teste, por sua conta e risco.** O autor não se responsabiliza por nenhum dano ao equipamento, perda de dados ou de garantia.

| Processador | Situação |
|---|---|
| SDM660 | Testado em emulador; falta a instalação limpa numa box |
| SM6225 | Deve funcionar; falta testar numa box. "Mais velocidade" fica desligado |
| Outros | O app tenta; se a box não liberar o acesso, nada muda |
| Android 14 e 15 | **Experimental:** passou no emulador; falta testar numa box |
| Android 11, 12, 16 | Ainda não. O app avisa e não altera nada |

## Instalar

1. Baixe o `ModMizin.apk` em [Releases](../../releases) e copie para um pendrive ou cartão.
2. Com o carro parado, ligue a box, coloque o pendrive ou cartão e abra o arquivo pelo instalador de APK da própria box.
3. Abra **MOD Mizin** na lista de apps, leia o aviso e toque em **Li e aceito**.
4. Siga os três passos: a box, o fundo, os apps da barra. Toque em **Ligar o MOD**.

Até esse último toque, nada muda na box.

## Usar

- Ícone na barra: abre o app ao lado do que está na tela. Tocar de novo deixa em tela cheia.
- Barra entre os apps: arraste para mudar o tamanho.
- Segurar o dedo num app, na tela Apps: fixar na barra ou tirar.
- Central, **Fundo da tela inicial**: Estrada, oito fotos prontas ou uma foto sua.
- Central, **Temperatura na barra**: vem desligada. Ligada, a box envia a região aproximada (uns 10 km) ao [Open-Meteo.com](https://open-meteo.com/) para saber a temperatura.

## Atualizar

Instale o `ModMizin.apk` novo por cima do antigo, do mesmo jeito. Os seus ajustes ficam.

## Remover

Central, **Remover o MOD**. A tela inicial e os ajustes de antes voltam. Reinicie a box no fim.

## Segurança

O MOD usa o acesso técnico da própria box, aberto só por dentro dela. A chave **Acesso técnico** da Central libera esse
acesso para a rede, sem senha: deixe desligada, a não ser durante uma manutenção.

## Se algo der errado

- "Esta box não liberou o acesso": reinicie e tente de novo. Se repetir, o modelo ainda não é compatível, e nada foi alterado.
- Para relatar um problema, [abra uma issue](../../issues/new/choose) com: processador, versão do Android e tela (aparecem no passo 1) e uma foto do que aconteceu.
