# Proposal

## Why

O LibreTV não tinha OpenSpec activo: toda a estrutura anterior foi removida na
limpeza, e daqui para a frente as alterações da app devem seguir o fluxo
spec-driven (proposal → specs → design → tasks → apply → archive). É preciso
recriar a estrutura base do zero e provar esse fluxo com uma change mínima,
sem tocar em comportamento da app.

## What Changes

- Inicializa `openspec/` (`config.yaml` com schema spec-driven e contexto em
  português) e os comandos/skills do OpenCode em `.opencode/` (6 comandos e 6
  skills `opsx-*`).
- Cria a change `bootstrap`, apenas de arranque/tooling, com artifacts
  completos e validação verde.
- Sem alterações ao código da app, testes ou builds; sem nova capability.
- A entrada do OpenSpec é emendada no commit único `LibreTV 0.1.0` e enviada
  com force push para `main`, mantendo um único commit no repo.

## Capabilities

### New Capabilities

- Nenhuma. Esta change só arranca a ferramenta; não introduz nem altera
  comportamento visível da app, por isso define `skip_specs: true` em
  `.openspec.yaml` em vez de inventar uma spec só para passar na validação.

### Modified Capabilities

- Nenhuma.

## Impact

- Novos paths no repo: `openspec/` e `.opencode/`.
- Nenhum ficheiro de `app/`, `core/` ou build é modificado.
- O commit único é emendado e o `main` remoto é actualizado com force push;
  o CI do GitHub correrá um novo `workflow run` para o SHA resultante.
