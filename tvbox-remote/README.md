# TV Mouse

Versão separada do Cursor for Android para usar o celular como touchpad/teclado e mostrar um ponteiro na TV Box.

## Configuração
1. Instale o mesmo APK no celular e na TV Box.
2. Na TV Box, abra **Configurar esta TV Box** e ative **TV Mouse cursor** em Acessibilidade.
3. Descubra o IP local da TV Box em Configurações → Rede → Wi-Fi.
4. No celular, abra **Usar como controle**, informe o IP e toque em **Conectar**.
5. Deslize no touchpad circular para mover o cursor e toque para clicar. Digite no campo e toque em **Enviar texto**.

A comunicação usa TCP na porta 45821, na rede local. O ponteiro é uma sobreposição de acessibilidade; cliques são executados pelo serviço de acessibilidade. O envio de texto usa a ação de edição do campo focado, cuja compatibilidade pode variar por aplicativo.

## Build
`gradle -p tvbox-remote assembleDebug`
