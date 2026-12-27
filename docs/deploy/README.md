# Deploy automático

Push na `main` → testes e build → imagem `ghcr.io/nobruaraujo/api-ai:<sha>` → deploy na VPS por SSH.

Na VPS, `scripts/deploy.sh` atualiza o repositório, baixa a imagem, faz backup do banco em
`~/backups/pre-deploy` e troca só o container do app. Se a versão nova não ficar saudável em 3 minutos,
ele volta para a anterior e o workflow falha. **O rollback não desfaz mudanças no banco**: para isso,
use o backup. Há alguns segundos de indisponibilidade em cada deploy.

Quando a versão nova não fica saudável, as últimas 500 linhas do log da aplicação ficam na VPS, em
`~/logs/failed-deploy/AAAAMMDD_HHMMSS_<sha>.log`, legíveis só pelo usuário de deploy. A saída do
workflow mostra o caminho. São mantidos os 10 arquivos mais recentes.

## Configuração (uma vez)

Os caminhos supõem o repositório em `/home/deploy/apps/api-ai`.

**1. Imagem pública.** Depois do primeiro push na `main` com este workflow, abra o pacote `api-ai` em
https://github.com/nobruaraujo?tab=packages → Package settings → Change visibility → Public.
A imagem não contém secrets; eles ficam só no `.env` da VPS.

**2. Repositório da VPS atualizado e sem alterações locais.**

```bash
cd ~/apps/api-ai && git status --short && git switch main && git pull --ff-only
```

**3. Chave exclusiva para o deploy.** No seu computador:

```bash
ssh-keygen -t ed25519 -N '' -C github-deploy -f ~/.ssh/api-ai-deploy
cat ~/.ssh/api-ai-deploy.pub
```

Na VPS, adicione uma linha em `~/.ssh/authorized_keys`. O prefixo impede que a chave faça qualquer
coisa além de rodar o script:

```
command="/home/deploy/apps/api-ai/scripts/deploy.sh",restrict ssh-ed25519 AAAA... github-deploy
```

**4. Ambiente e secrets no GitHub.** No seu computador, use o IP da VPS (o domínio aponta para o Cloudflare):

```bash
IP=<ip-da-vps>
gh api -X PUT repos/nobruaraujo/api-ai/environments/production
gh secret set VPS_HOST --env production --body "$IP"
gh secret set VPS_SSH_KEY --env production < ~/.ssh/api-ai-deploy
ssh-keygen -F "$IP" | grep -v '^#' | gh secret set VPS_KNOWN_HOSTS --env production
```

O último comando usa a identidade da VPS que o seu computador já conhece. Se `ssh-keygen -F` não
mostrar nada, conecte uma vez por SSH usando o IP.

**5. Primeiro deploy, manual.** Com o SHA completo de um commit já publicado:

```bash
gh workflow run deploy.yml -f sha=<sha>
```

**6. Ligar o deploy automático**, só depois que o manual funcionar:

```bash
gh variable set DEPLOY_ENABLED --body true
```

## Rollback

Rode o mesmo comando do item 5 com o SHA da versão desejada. Para impedir que o próximo merge publique
de novo, desligue antes: `gh variable set DEPLOY_ENABLED --body false`.
