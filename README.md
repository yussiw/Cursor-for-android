# Cursor for Android

Cursor flutuante minimalista: sem touchpad, joystick, mousepad ou painel de setas.

## Protótipo

- Ponteiro visual flutuante sobre outros apps via AccessibilityService.
- Arraste o dedo em qualquer lugar da tela para mover o ponteiro relativamente ao movimento do dedo.
- Solte sem mover para clicar na posição do ponteiro.
- O ponteiro não captura os toques: a tela continua recebendo os eventos.
- APK debug gerado pelo GitHub Actions.

## Instalação

1. Instale Cursor.
2. Abra e toque em **Ativar acessibilidade**.
3. Ative o serviço Cursor nas configurações de Acessibilidade.
4. Autorize a exploração por toque, necessária para o Android entregar os movimentos globais ao serviço.
5. Volte para qualquer app: arraste o dedo em qualquer lugar para mover o ponteiro e solte sem mover para clicar.

> O controle usa eventos globais de toque do serviço de acessibilidade. O comportamento pode variar entre versões e fabricantes do Android.
