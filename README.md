# B13 MAPPER PRO — Fase 2

## Como compilar
1. Android Studio (Koala ou mais novo). Abra a pasta `B13MapperPro`.
2. SDK Manager → SDK Tools: instale **NDK (Side by side)** e **CMake 3.22.1**.
3. Sync do Gradle e Run em um aparelho com Android 10+.
4. Instale o app **Shizuku**, inicie o serviço (depuração sem fio ou root) e autorize o B13.

## Como o mapeamento funciona
```
teclado / mouse / controle
        │  /dev/input/event*  (EVIOCGRAB: o Android deixa de receber)
        ▼
 processo do Shizuku (uid shell)
   motor C++  ──►  fila de toques  ──►  InputManager.injectInputEvent (multitoque)
        │
        └─ estado do cursor ──► app (overlay desenha a seta B13)
```
- **Cursor próprio:** seta desenhada por código (Path) numa janela de sobreposição que não recebe toques.
- **Modo CURSOR:** o mouse move a seta; clique esquerdo = toque na posição da seta.
- **Modo MIRA:** o mouse "arrasta um dedo" na área LOOK (volta ao centro ao chegar na borda); botões do mouse viram TAPs.
- **WASD / analógico esquerdo:** analógico virtual (STICK). **Analógico direito:** mira.
- **F1** alterna CURSOR/MIRA. **F12** pausa e devolve teclado/mouse ao Android.
- Serviço em primeiro plano mantém o app vivo (sem Acessibilidade).

## Perfil
Aba **Mapear → Perfil de mapeamento**: texto com STICK, LOOK, CURSOR, TOGGLE, PAUSE, PAD e TAP (o próprio arquivo explica a sintaxe).
Erros são validados com número da linha. O editor visual chega na fase 3.

## Limitações conhecidas
- Mapeia para jogos em **paisagem**.
- Sem tela de seleção por dispositivo: todos os teclados, mouses e controles físicos são capturados.
- Roda de rolagem do mouse e sensores ainda não mapeados.
- Jogos com antitrapaça podem detectar toque injetado.
- Não compilado/testado em aparelho pelo autor: se der erro de build, envie o log.
