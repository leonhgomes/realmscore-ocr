# RealmLens

*[Read in English](README.md)*

O RealmLens calcula os pontos das mãos do jogo de cartas *Fantasy Realms* a partir de uma foto. Aponte a câmera para as cartas no fim da rodada, confira a lista de cartas reconhecidas e veja os pontos de cada carta e o total de cada jogador. Funciona totalmente sem internet.

> App de fã, não oficial. Não tem ligação com a Strohmann Games, a WizKids nem as editoras do jogo. Não contém artes do jogo.

## Baixar e instalar

Precisa do Android 10 ou mais novo.

1. No celular, abra a [versão mais recente](https://github.com/leonhgomes/realmscore-ocr/releases/latest) e baixe o arquivo que termina em `.apk`.
2. Abra o arquivo baixado. Se o Android pedir, permita que o navegador instale apps desconhecidos.
3. Toque em **Instalar**.

**Para atualizar,** baixe o APK novo e instale por cima do antigo. Suas configurações são mantidas. Não desinstale o app antes, porque isso apaga as configurações.

## O que ele faz

- **Reconhece as cartas com a câmera.** Os nomes aparecem ao vivo sobre a imagem, e a mão inteira é lida de uma vez. O reconhecimento acontece no próprio celular.
- **Pontua a mesa toda.** Informe a mão de cada jogador e o descarte, por foto ou pela lista, e veja o placar. Um botão limpa tudo para a próxima partida.
- **Explica os pontos.** Em cada carta dá para ver os bônus, as penalidades e as anulações que levaram ao resultado.
- **Expansão Cursed Hoard.** Inclui os novos naipes e os itens amaldiçoados, que também são reconhecidos na foto. A expansão pode ser desligada em Opções.
- **Idiomas.** A interface e os nomes das cartas estão em português do Brasil, inglês e alemão. A expansão não foi lançada no Brasil, então os termos dela em português são uma tradução livre.

## Privacidade

A única permissão que o app pede ao Android é a da câmera. Ele não tem permissão de internet, então as fotos e as mãos não saem do celular. Não há contas, anúncios nem rastreadores.

## Créditos e agradecimentos

O RealmLens é uma versão modificada (fork) do **[RealmScore](https://github.com/BastianSetter/realmscore)**, criado por **[Bastian Setter](https://github.com/BastianSetter)**.

Obrigado, Bastian, por criar o RealmScore e compartilhá-lo como software livre. O cálculo dos pontos com todas as regras do jogo, os dados das cartas, a primeira versão da leitura pela câmera e boa parte da interface são trabalho dele. Sem isso, o RealmLens não existiria.

O fork foi iniciado em dezembro de 2026 por [Leonardo](https://github.com/leonhgomes), a partir do RealmScore 1.4.0. Ele acrescenta o português, o reconhecimento das cartas da expansão e dos itens amaldiçoados, o reconhecimento ao vivo na câmera e a tela que pontua a mesa toda. As partidas, o histórico e as estatísticas do RealmScore ficam escondidos aqui; se você quer esses recursos, use o app original. Relate problemas do RealmLens aqui, não no projeto original.

A leitura de texto usa o [Google ML Kit](https://developers.google.com/ml-kit/vision/text-recognition/v2), que não é software livre.

## Compilar

Abra o projeto no Android Studio e escolha a variante `playDebug`, ou rode:

```
./gradlew :app:assemblePlayDebug
```

O `assemblePlayRelease` gera um APK sem assinatura, a menos que exista na raiz do projeto um arquivo `keystore.properties` com `storeFile`, `storePassword`, `keyAlias` e `keyPassword`. Esse arquivo e a chave nunca podem ser versionados.

## Licença

GPL-3.0-or-later, como o original. Veja [LICENSE](LICENSE).
