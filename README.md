# Mapeador Android

Base inicial de um app Android para manter uma biblioteca local de apps e jogos,
abri-los normalmente, guardar preferências e exibir um painel flutuante.

## Gerar o APK pelo GitHub

1. Envie este projeto para um repositório GitHub.
2. Em **Actions**, execute **Build Android APK** (ou faça um push).
3. Baixe o artefato `mapeador-debug-apk` da execução concluída.

O workflow gera um APK de depuração, que não é destinado à publicação na Play Store.
Instale o Shizuku separadamente e inicie-o no aparelho antes de solicitar a
permissão pelo Mapeador.

## Escopo desta versão

A biblioteca e os controles de sensibilidade, aceleração, suspensão e captura
salvam preferências no próprio dispositivo. O painel flutuante precisa da
permissão "Exibir sobre outros apps", concedida manualmente nas configurações do
Android. A integração Shizuku solicita a permissão do serviço, mas não executa
comandos privilegiados para injetar mouse ou teclas em outros aplicativos.
