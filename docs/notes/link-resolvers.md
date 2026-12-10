# Mochy Music link resolvers

Mochy can resolve a track URL into a link for another streaming platform. This lets users find and open, copy, or share the same track on their preferred music service.

The feature uses configurable **Kurl-compatible resolvers**. Kurl is the default resolver, and users can add their own compatible endpoints.

## How it works

1. Open the song-sharing sheet.
2. Select the streaming-link option.
3. Choose a destination streaming platform.
4. Mochy sends the original track URL to the configured resolver.
5. The resolver returns a matching destination URL when available.
6. Choose **Open**, **Copy**, or **Share**.

The Copy action places the resolved destination URL on the Android clipboard, not the original source URL.

## Resolver configuration

Mochy's resolver settings allow users to:

- Enable or disable individual resolvers.
- Add custom Kurl-compatible endpoints.
- Test individual resolvers.
- Change resolver priority by rearranging the list.
- Restore the default resolver configuration.

The default configuration uses Kurl.

## Kurl integration

Kurl is an open-source music-link resolver.

- Repository: https://github.com/johnshields/kurl
- API documentation: https://github.com/johnshields/kurl/blob/main/.assets/API.md

Mochy communicates with Kurl through its HTTP API. It does not bundle Kurl's implementation source code.

### Default endpoint

The default public endpoint configured in Mochy is:

`https://kurl-api.fromlost.com`

The public endpoint is independently operated. Its availability, usage limits, and service policies are controlled by its operator.

### API request

Mochy sends a POST request to:

`{endpoint}/api/kurl`

Example:

```http
POST /api/kurl
Accept: application/json
Content-Type: application/json
```

Request body:

```json
{
  "url": "https://open.spotify.com/track/...",
  "target_platform": "appleMusic"
}
```

The `url` field contains the original track URL. The `target_platform` field identifies the destination service.

### API response

Mochy expects a successful response containing:

```json
{
  "status": "success",
  "data": {
    "resolved_url": "https://music.apple.com/...",
    "title": "Track title",
    "artist": "Artist name",
    "via": "isrc"
  }
}
```

Unknown JSON fields are ignored.

The important field is `data.resolved_url`. Mochy validates the returned link before making it available to the user.

A result identified as a search fallback (`via: "search"`) is treated as approximate rather than an exact match.

### Error handling

Mochy handles common resolver failures:

- HTTP 404 or a not-found response: no matching track was found.
- Other unsuccessful HTTP responses: the resolver returned an HTTP error.
- Invalid JSON or missing track data: the response could not be used.
- Invalid or non-HTTPS destination URL: the returned link is rejected.
- Network failures: the resolver could not be reached.

## Add a custom Kurl-compatible resolver

The **Add custom Kurl-compatible resolver** action accepts an HTTPS base URL.

For example:

`https://your-worker.example.workers.dev`

Mochy automatically normalizes the endpoint and appends:

`/api/kurl`

You can also paste the full `/api/kurl` endpoint. Mochy removes the suffix before constructing the request, preventing a duplicated path.

A custom endpoint must:

- Accept POST requests at `/api/kurl`.
- Accept the `url` and `target_platform` JSON fields.
- Support the platform identifiers used by Mochy.
- Return the expected Kurl response structure.
- Return usable HTTPS destination URLs.

A custom endpoint can be a self-hosted Kurl deployment or another service implementing the compatible API contract.

## Self-host Kurl with Cloudflare Workers

You can host your own Kurl instance instead of depending on the public Kurl endpoint.

This gives you control over the deployment and the endpoint used by Mochy.

### Requirements

Kurl's repository describes an API built with Python on Cloudflare Workers using Pyodide. Its deployment configuration also uses Cloudflare storage resources, including Workers KV and D1.

You will need:

- A GitHub account.
- A Cloudflare account.
- Python and the tooling required by the repository.
- Your own Cloudflare KV and D1 resources.
- Any additional bindings or secrets required by the current deployment configuration.

### Get the source

```bash
git clone https://github.com/johnshields/kurl.git
cd kurl
```

### Set up the API

```bash
cd api
pip install uv
uv tool install workers-py
```

### Run locally

```bash
pywrangler dev
```

The local development server is normally available at:

`http://localhost:8787`

### Configure Cloudflare resources

Before deploying:

1. Review the current `api/wrangler.toml`.
2. Create your own KV namespace and D1 database.
3. Configure their resource IDs in your local deployment configuration.
4. Configure any additional bindings and secrets required by the current repository.
5. Review the repository's deployment scripts and CI workflows.

Do not reuse the upstream project's Cloudflare resource IDs or private credentials.

### Deploy

Follow the current deployment instructions in the Kurl repository and Cloudflare documentation:

- Kurl repository: https://github.com/johnshields/kurl
- Cloudflare Workers guide: https://developers.cloudflare.com/workers/get-started/guide/
- Cloudflare Workers Builds: https://developers.cloudflare.com/workers/ci-cd/builds/

Review the deployment workflow before running it. Do not assume that deploying only the API directory is sufficient if the current project requires additional resources or services.

Once deployed, copy your HTTPS Worker URL and add it in Mochy's custom Kurl-compatible resolver settings.

## Testing a resolver

Mochy provides an individual **Test** action for configured resolvers.

Use a valid HTTPS track URL when testing. A successful test indicates that the resolver returned a usable destination link for the test request.

Testing is performed on demand. It is not a continuous availability check or a guarantee that every track and destination platform will resolve successfully.

Results can depend on:

- Resolver endpoint availability.
- Upstream music-service availability.
- Track metadata and matching accuracy.
- Network conditions and rate limits.
- Cache state.

## Security and privacy

- Custom resolver endpoints must use HTTPS.
- Mochy validates returned destination URLs before using them.
- Only configure endpoints that you trust.
- Do not expose private API credentials in the Android application or public source code.
- Avoid logging full track URLs or user credentials unnecessarily.
- A self-hosted endpoint is controlled by its operator, who may receive the track URLs sent by Mochy.

The current Kurl adapter sends the track URL and target platform in its POST request. It does not add an API-key authorization header.

If a future deployment requires authentication, the adapter and its configuration will need to support that authentication securely. A Worker URL alone does not configure API-key authentication.

## Attribution and licensing

Kurl repository:

https://github.com/johnshields/kurl

The Kurl repository declares the MIT License.

Mochy uses Kurl's HTTP API and does not bundle Kurl's implementation source code. Preserve the applicable copyright and license notices if Kurl source code is incorporated or redistributed in the future.

Kurl is an independently maintained project. Its inclusion as an optional resolver does not imply official endorsement or affiliation between Kurl and Mochy Music.
