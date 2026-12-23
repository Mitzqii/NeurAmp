# NeurAmp

Player de música leve pro Android (10+), sem nenhuma dependência externa. Tem dois temas: **Cyberpunk** e **Windows 98**.

## Recursos
- Lê a biblioteca do aparelho (MediaStore), tem busca e também abre arquivos avulsos pelo seletor ou pelo "Abrir com".
- Formatos: MP3, FLAC, OGG Vorbis, Opus, WAV, AAC/M4A, MIDI, AMR e 3GP. É o decodificador nativo do Android.
- Equalizador do sistema, com presets, bandas ajustáveis e reforço de graves.
- Notificação com controles e tela de bloqueio, aceita botão de fone, pausa quando o fone desconecta e respeita o foco de áudio.
- Playlists: criar, renomear, excluir, reordenar; segurar uma faixa adiciona a uma lista; modo de seleção múltipla.
- Aleatório, repetir tudo / repetir uma, e retoma a última faixa ao abrir.
- Editor de cores com 5 canais por tema (RGB + hex), presets e prévia ao vivo.
- Visualizador decorativo, que dá pra desligar.

## Compilar
O GitHub Actions gera o APK a cada push (artifact `NeurAmp-apk`). O projeto também abre direto no Android Studio.
O build usa a mesma chave fixa dos outros apps (a do HexCore), então as atualizações instalam por cima sem precisar desinstalar.
