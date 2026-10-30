# Frontend API guide

`propzen-api-guide.html` is the guide for frontend developers: every API in the order a user meets it, each with a
ready-to-run `curl` and the exact response the app gave. Open it in a browser (it needs no server). A shareable copy is
published at https://claude.ai/artifact/AjReLhwVRkVBkzb1hLDZtC (private until shared from its Share menu).

| File | What it is |
| --- | --- |
| `propzen-api-guide.html` | The guide |
| `frontend-flow.json` | The recording it was built from: every call, its request and response (tokens cut short) |
| `tools/frontend_flow.py` | Runs the whole user journey against a running app and writes `frontend-flow.json` |
| `tools/build_guide.py` | Turns `frontend-flow.json` into the HTML page (the endpoint descriptions live here) |
| `tools/GenPhotos.java`, `tools/GenPhotos2.java` | Make the demo JPEG photos the recording uploads |

## Regenerating after API changes

The recording runs on its own fresh database, so your local data is never touched. From the repo root, with
PostgreSQL, Redis, ElasticMQ and MinIO running and the app built (`./mvnw package -DskipTests`):

```
# 1. A fresh database (as your PostgreSQL admin user), and an empty Redis database 3
psql -d postgres -c "drop database if exists propzen_docs" -c "create database propzen_docs owner propzen"
psql -d propzen_docs -c "create extension postgis"
redis-cli -p <your redis port> -n 3 flushdb

# 2. Demo photos
mkdir -p /tmp/propzen-photos
java docs/api/tools/GenPhotos.java /tmp/propzen-photos
java docs/api/tools/GenPhotos2.java /tmp/propzen-photos

# 3. The demo admin, then the app on that database (stop any other app on port 8080 first)
DB_NAME=propzen_docs REDIS_DATABASE=3 java -jar target/propzen-0.0.1-SNAPSHOT.jar \
  --create-admin --email=admin@propzen-demo.in --name="Demo Admin" --phone=9876500001
DB_NAME=propzen_docs REDIS_DATABASE=3 java -jar target/propzen-0.0.1-SNAPSHOT.jar --logging.file.name=/tmp/propzen-docs.log

# 4. In another terminal: record, then build the page
python3 docs/api/tools/frontend_flow.py /tmp/propzen-docs.log /tmp/propzen-photos docs/api/frontend-flow.json
python3 docs/api/tools/build_guide.py docs/api/frontend-flow.json /tmp/guide-body.html
{ printf '<!doctype html>\n<html lang="en">\n<meta charset="utf-8">\n<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">\n'; \
  cat /tmp/guide-body.html; printf '\n</html>\n'; } > docs/api/propzen-api-guide.html
```

The recording reads the one-time codes from the app log (`--logging.file.name`), where the local fake SMS and email
senders write them. It stops at the first call whose status isn't the expected one. A new endpoint needs a step in
`frontend_flow.py` and a row in `ENDPOINTS` in `build_guide.py` (the build refuses to run if an endpoint has no row).
