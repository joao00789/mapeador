# B13 MAUSE PRO — Android

Mapeador real de teclado, mouse e controle para Android, com ativação via **Shizuku** e motor de entrada via **AccessibilityService**.

Visual inspirado no app do vídeo de referência (biblioteca de jogos em carrossel, adicionar jogo, conta, configurações, assistente Shizuku em 3 passos, editor de keymap com componentes), com código próprio, cores **vinho tinto** e nome/logo **B13 MAUSE PRO**. Não foram copiados textos, imagens ou marca do app de referência, e o app **não inclui** Loteria nem VIP pago via Pix — a Conta é local (nível + check-in diário, sem compras).

> **Honestidade técnica (importante):** o Shizuku sozinho NÃO injeta toques nem mapeia teclado/mouse em jogos. Ele só amplia permissões do sistema (ex.: conceder `SYSTEM_ALERT_WINDOW`, rodar comandos com privilégio ADB). O mapeamento de verdade neste projeto é feito por:
> 1. `InputDevice` / `KeyEvent` / `MotionEvent` — detecção real de dispositivos físicos;
> 2. `MapperAccessibilityService` — intercepta teclas/botões e converte em `dispatchGesture()` (toque na tela) no ponto configurado no HUD;
> 3. Overlay (`SYSTEM_ALERT_WINDOW`) — painel flutuante e HUD sobre o jogo.
>
> Jogos que bloqueiam Accessibility / gestos, ou que exigem root/injeção clandestina, **não serão mapeados** — o app mostra isso no Diagnóstico, em vez de fingir que funciona. Não há bypass de anti-cheat, root obrigatório ou injeção oculta.

## Como abrir / gerar o APK
1. Android Studio Hedgehog+ / Giraffe+
2. Open > este projeto
3. Sync Gradle (internet na primeira vez)
4. Rodar num celular Android 10+ (emulador não testa mouse/teclado físico nem Shizuku direito)

**APK pelo GitHub (repositório `joao00789/mapeador`):** o workflow `.github/workflows/build-apk.yml` já existe no repo e roda a cada push — Gradle 8.9, Java 17, SDK 35, `assembleDebug`. O artefato sai como `mapeador-debug-apk` na aba Actions da execução. O projeto aqui usa Groovy DSL, `compileSdk/targetSdk 35` e AGP 8.7.3 justamente para casar com esse workflow. APK de depuração, não destinado à Play Store.

## Fluxo de uso real
1. Instale o **Shizuku** (Play Store) e inicie pelo PC/ADB ou sem fio, conforme o app Shizuku pede.
2. No B13: **Conectar Shizuku** > autorizar.
3. Ative o serviço de acessibilidade: **B13 Mapper > Ativar Acessibilidade**.
4. Conceda **Sobrepor a outros apps**.
5. Conecte mouse/teclado/controle USB ou Bluetooth — eles aparecem em **Dispositivos** com nome, tipo e teste.
6. **Adicionar jogo** > escolha o pacote instalado > crie um perfil.
7. **Editor de HUD**: arraste os botões, redimensione, associe tecla/mouse/controle, ajuste opacidade.
8. **Iniciar mapeamento** > abra o jogo > painel flutuante controla parar/editar.

## Estrutura
```
app/src/main/java/com/b13/mapper/
  MainActivity.kt            UI principal (Compose, Material 3)
  ui/                        Telas: Home, Devices, HudEditor, Profiles, Settings, Help, Diagnostics
  engine/MapperService.kt    AccessibilityService + motor de entrada
  engine/InputEngine.kt      Mapa tecla->ação, anti-duplicata, zona morta
  device/DeviceManager.kt    InputDevice, InputManager, teste de botões
  profile/ProfileManager.kt  Perfis por jogo, JSON, export/import, autosave
  overlay/OverlayService.kt  Painel flutuante + HUD
  shizuku/ShizukuManager.kt  Verificação, binder, permissão, status
  data/Models.kt             Profile, HudButton, AnalogStick, GameInfo
AndroidManifest.xml          Permissões reais declaradas
```

## Permissões pedidas — e por quê
| Permissão | Para quê |
|---|---|
| AccessibilityService | Interceptar teclas e disparar toques via `dispatchGesture` |
| SYSTEM_ALERT_WINDOW | HUD e painel flutuante sobre o jogo |
| FOREGROUND_SERVICE | Manter o motor rodando sem ser morto |
| BLUETOOTH_CONNECT / USB | Listar e testar dispositivos |
| Shizuku | Conceder permissões / diagnósticos avançados via ADB |

## Limitações conhecidas
- `dispatchGesture` só funciona com o serviço de acessibilidade ativo.
- Alguns jogos ignoram gestos de acessibilidade ou detectam overlay — o Diagnóstico avisa.
- Captura de ponteiro (`requestPointerCapture`) só em Android 8+ e depende do app em foco.
- Sem Shizuku o app funciona no modo básico (acessibilidade + overlay), sem os recursos extras via ADB.
