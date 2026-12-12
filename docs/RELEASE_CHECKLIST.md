# Checklist de release

Verificação manual mínima depois de publicar um APK. Correr primeiro
`scripts/release-check.sh` (arranque automático); esta lista cobre o
percurso essencial que só um humano confirma na TV.

- [ ] A app abre na guia/ecrã inicial sem crash.
- [ ] Adicionar uma playlist M3U (URL e/ou ficheiro local) — carrega e sincroniza.
- [ ] Tocar um canal ao vivo — vídeo e áudio OK; pause/retomar funciona.
- [ ] Abrir a guia (EPG) — programas visíveis, navegar com o cursor não engana.
- [ ] Abrir as Definições — todas as secções abrem; Sair/Voltar fecha.
- [ ] (Se aplicável à versão) gravar um programa curto e reproduzi-lo em Gravações.

Se algo falhar: parar, guardar o logcat (`adb logcat -d`) e registar o passo que falhou antes de nova release.
