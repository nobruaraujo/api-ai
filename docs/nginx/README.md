# Nginx (VPS)

`api-ai.conf` é a cópia versionada de `/etc/nginx/sites-available/api-ai` na VPS.
**Este arquivo é a fonte da verdade**: altere aqui, faça commit e só então aplique na VPS.

## O que ele faz

| Rota | Comportamento |
|---|---|
| `/api/*` | proxy para o app (JWT validado pelo app), 10 req/s por IP, burst 20 |
| `/api/auth/login` | 5 req/min por IP, burst 5, excedente → `429` (BCrypt é caro: força bruta / CPU) |
| `/api/chat/*` | `404` (canal interno da IA, nunca exposto) |
| `/whatsapp/callback` | só `POST`, proxy para o app (assinatura Twilio validada pelo app) |
| `/actuator/health` | proxy, caminho exato |
| qualquer outra rota | `404` |

O IP real do cliente vem de `CF-Connecting-IP`, aceito **apenas** quando a conexão vem de um IP do
Cloudflare (`set_real_ip_from`). Assim os rate limits contam o usuário, não a borda do Cloudflare.

## Como aplicar

```bash
scp docs/nginx/api-ai.conf deploy@<vps>:~/api-ai.nginx.new
ssh -t deploy@<vps> 'sudo cp /etc/nginx/sites-available/api-ai /etc/nginx/sites-available/api-ai.bak \
  && sudo cp ~/api-ai.nginx.new /etc/nginx/sites-available/api-ai \
  && sudo nginx -t && sudo systemctl reload nginx && echo APLICADO'
```

**Sempre termine com `reload`.** Editar o arquivo sem recarregar não muda nada: o Nginx continua
com a configuração antiga em memória. Em dez/2026 isso deixou o arquivo e a configuração em execução
divergentes por dias sem ninguém perceber. Para checar quando foi o último reload:
`ps -o lstart= -C nginx | tail -1` (início do worker) e comparar com `ls -l --time-style=full-iso`
do arquivo.

## Atualizar as faixas de IP do Cloudflare

As linhas `set_real_ip_from` vêm de https://www.cloudflare.com/ips-v4 e https://www.cloudflare.com/ips-v6
(geradas em 2026-12-24). Elas mudam raramente; para regenerar:

```bash
{ curl -fsS https://www.cloudflare.com/ips-v4; echo; curl -fsS https://www.cloudflare.com/ips-v6; } \
  | grep / | sed 's|^|set_real_ip_from |; s|$|;|'
```

## Validação rápida (de fora)

```bash
B=https://novak.dev.br
curl -s -o /dev/null -w '%{http_code}\n' $B/actuator/health          # 200
curl -s -o /dev/null -w '%{http_code}\n' $B/api/barbers/1            # 401 (app)
curl -s -o /dev/null -w '%{http_code}\n' -X POST $B/api/chat/send    # 404 (nginx)
curl -s -o /dev/null -w '%{http_code}\n' $B/qualquer                 # 404 (nginx)
curl -s -o /dev/null -w '%{http_code}\n' -X POST $B/whatsapp/callback # 403 (app, sem assinatura)
```
