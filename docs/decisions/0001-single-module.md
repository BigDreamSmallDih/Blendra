# 0001: Single Gradle module with package boundaries

Status: accepted.

Splitting into many Gradle modules before the domain model exists mostly adds
build time and configuration, which hurts low-resource dev machines and CI.
We keep one `app` module with strict package boundaries (see
`architecture.md`) and split into modules once a boundary is stable (likely
`scene` and `storage` first, since they have no Android UI dependency).
