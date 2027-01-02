### API Versions and Endpoints

#### The rule

1. Each API version has a list of the endpoints it offers: its own endpoints and the older versions' endpoints.
2. Some older endpoints are deliberately left off that list, for example the v4.0.0 grant endpoint at v5.1.0. This is done with a list called `excludeEndpoints`.
3. An endpoint left off the list is missing from that version's documentation, and that version doesn't answer requests for it either. A request for it gets a 404.
4. So the documentation and the endpoints actually answered always match.

In short: if a version's resource docs list an endpoint, that version serves it. If they don't list it, a request for it under that version gets a 404.

#### The list of a version

- The list of v1.2.1 is its own endpoints.
- The list of each later version is the list of the version below it, plus its own endpoints. Where two endpoints have the same verb and URL, the newer one is kept.
- The version's `excludeEndpoints` list is then taken out. A version above inherits what was taken out, because its list is built from the one below.

#### Switching endpoints off and on

These props take endpoints out of the list at every version:

- `api_disabled_endpoints` names the endpoints to switch off, by operation id, for example `api_disabled_endpoints=[OBPv6.0.0-getBanks]`. A disabled endpoint is not listed and not served at any version. An older endpoint with the same verb and URL does not answer in its place.
- `api_enabled_endpoints`, when it is set, names the only endpoints that are listed and served.

An operation id names the version that implements the endpoint, not the version it is called under. For example, `GET /obp/v7.0.0/banks` is `OBPv6.0.0-getBanks`, because v7.0.0 has no `getBanks` of its own. The resource docs of a version show each endpoint's `operation_id`, so read the ids from there when you write these props.

#### Switching versions off and on

`api_disabled_versions` and `api_enabled_versions` decide which version prefixes answer at all, for example `api_enabled_versions=[OBPv5.1.0,BGv1.3]`. They are read when OBP-API starts, so a change needs a restart.

A version that is switched off answers no request under its prefix, for example `/obp/v4.0.0/`, and its resource docs are refused. Its endpoints stay available under the higher versions whose lists include them, because that is how a higher version includes the older ones. To stop an endpoint being served anywhere, switch off the endpoint, not its version.

#### For developers

Each version's routes answer its own endpoints. A request they do not answer goes to the version's bridge, which rewrites the prefix and passes the request to the version below: `/obp/v7.0.0/...` becomes `/obp/v6.0.0/...`, and so on down to v1.2.1. Before passing a request down, each bridge asks `Http4sResourceDocAggregation.BridgeCheck.mayPassDown`, which refuses it in two cases:

- One of the version's own routes serves the request. That route did not answer because its endpoint is switched off, and an older endpoint must not answer instead.
- An endpoint the version's `excludeEndpoints` list leaves out would serve the request.

The lists are built in `Http4sResourceDocAggregation`, and `ResourceDocRegistry.servedDocsFor` applies the props to them. The resource-docs endpoints list exactly what `servedDocsFor` gives.

`ResourceDocsMirrorServedEndpointsTest` checks the rule for every OBP version, with the default props and with endpoints switched off and on. `VersionPropsMirrorTest` checks it with versions switched off and on, in JVMs of its own (CI shards 13 and 14, and `run_tests_parallel.sh`).
