# Tasks

## 1. Estrutura OpenSpec

- [x] 1.1 Inicializar o OpenSpec com `openspec init --tools opencode --language pt` e verificar que `openspec/config.yaml` e os 6 comandos/skills em `.opencode/` existem
- [x] 1.2 Criar a change `bootstrap` com `openspec new change bootstrap` e verificar `openspec/changes/bootstrap/` com `README.md` e `.openspec.yaml`

## 2. Artifacts da change

- [x] 2.1 Escrever `proposal.md` (Why, What Changes, Capabilities vazias com justificação, Impact) e verificar que `openspec status --change bootstrap` deixa de bloquear design
- [x] 2.2 Escrever `design.md` (Context, Goals/Non-Goals, Decisions, Risks, Migration Plan) sem perguntas abertas que mudem o âmbito
- [x] 2.3 Definir `skip_specs: true` em `.openspec.yaml` e escrever `tasks.md` com verificação em cada tarefa

## 3. Validação e publicação

- [x] 3.1 Correr `openspec validate --all --strict` e confirmar saída verde sem erros
- [x] 3.2 Emendar no commit único: `git add -A && git commit --amend --no-edit` e verificar `git log --oneline` com um só commit e `git status` limpo
- [x] 3.3 Fazer `git push --force origin main` e verificar com `git ls-remote origin` que `HEAD`/`main` apontam para o novo SHA, sem tags

## Workflow follow-up

- Arquivar a change `bootstrap` quando o utilizador quiser fechar o arranque.
- Verificar o resultado arquivado (specs sync sem deltas, dada a ausência de capabilities).
