# Design

## Context

Ver `proposal.md` — Why. O repo tem um único commit (`LibreTV 0.1.0`), `main`
seguindo `origin` (`DexterLabX/libretv`), sem tags. O CLI OpenSpec 1.14.3 está
instalado e o `openspec init --tools opencode --language pt` já criou
`openspec/config.yaml` e `.opencode/` (6 comandos/skills `opsx-*`).

## Goals / Non-Goals

**Goals:**

- Deixar o workflow spec-driven pronto a usar: `openspec/` inicializado e uma
  change `bootstrap` completa e validada como prova do fluxo.
- Manter a regra de histórico único: tudo emendado no commit `LibreTV 0.1.0`.

**Non-Goals:**

- Nenhuma alteração ao código da app, testes ou builds.
- Nenhuma capability/spec nova: arranque de ferramenta não muda comportamento.
- Arquivar a change nesta fase — fica activa para servir de exemplo inicial.

## Decisions

- **Schema `spec-driven` e língua pt no `config.yaml`** — é o esquema por
  omissão do init e mantém headings estruturais e SHALL/MUST em inglês, com o
  texto dos artifacts em português de Portugal.
- **`skip_specs: true` em `.openspec.yaml`** — a change é tooling/docs puro;
  inventar uma capability só para satisfazer a validação criaria uma spec
  sem comportamento observável. Alternativa rejeitada: capability decorativa
  `openspec-bootstrap`.
- **Emendar no commit único + force push** — coerente com a limpeza já feita
  (um só commit, um só workflow run). Alternativa rejeitada: segundo commit
  normal, que quebraria a regra de histórico único que o utilizador definiu.

## Risks / Trade-offs

- [Force push reescreve o `main` remoto] → é o comportamento desejado e já
  usado na limpeza; trabalho está só neste clone e a árvore está limpa à parte
  dos ficheiros novos do OpenSpec.
- [`skip_specs` pode esconder ausência de specs em changes futuras] →
  só esta change de arranque o usa; changes de comportamento declaram
  capabilities na proposal.

## Migration Plan

1. Completar artifacts (`proposal.md`, `design.md`, `tasks.md`) e
   `skip_specs: true`.
2. `openspec validate --all --strict` verde.
3. `git add -A`, `git commit --amend --no-edit`, `git push --force origin main`.
4. Verificar `git ls-remote origin` e o workflow run do novo SHA no GitHub.
   Rollback: reverter para o SHA anterior com novo force push.
