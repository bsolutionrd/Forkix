# Worker de reseñas de FORKIX

API mínima para reseñas y estrellas por app. La app Android usa la constante `https://forkix-api.perezsystems.com`. Si la API no responde, la sección de reseñas se oculta.

**No despliegues este Worker desde el agente.** El despliegue lo hace el mantenedor.

## Nombres

- Worker: `forkix-reviews`
- Base D1: `forkix-reviews`
- Dominio de la API: `forkix-api.perezsystems.com`
- Ruta: el Worker atiende `/reviews/:appId`, `/ratings` y `POST /reviews` en la raíz del dominio.

## Endpoints

- `GET /reviews/:appId` — promedio, cantidad y lista de reseñas.
- `GET /ratings?ids=app1,app2` — promedios en lote.
- `POST /reviews` — cuerpo JSON `{ appId, stars, comment, deviceId }`. Una reseña por app y dispositivo. Comentario máximo 280 caracteres. Límite básico de frecuencia.

## Despliegue

1. Instala Wrangler e inicia sesión en la cuenta de Cloudflare que tenga la zona `perezsystems.com`.
2. Crea la base D1:

```bash
cd backend/reviews-worker
npx wrangler d1 create forkix-reviews
```

3. Copia el `database_id` que devuelve el comando y pégalo en `wrangler.toml` (`database_id`).
4. Aplica el esquema:

```bash
npx wrangler d1 execute forkix-reviews --remote --file=./schema.sql
```

5. Publica el Worker:

```bash
npx wrangler deploy
```

6. En Cloudflare, asocia el Worker `forkix-reviews` al hostname `forkix-api.perezsystems.com` (ruta `forkix-api.perezsystems.com/*` o un Custom Domain). El DNS debe apuntar a Cloudflare.
7. Comprueba:

```bash
curl -sS https://forkix-api.perezsystems.com/ratings?ids=newpipe
```

La app no necesita cambios: ya apunta a esa URL base.
