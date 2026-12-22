# Modules

```
:app                  MainActivity, navigation, wiring
:core:ipc             AIDL contract with the companion app
:data                 Room, DataStore
:domain               models, use cases (plain Kotlin)
:webui                browser workspace assets (plain HTML, CSS, JavaScript)
```

Dependencies only point one way: `:app` → `:core:*` / `:data` / `:webui` → `:domain`.

## Rules

- `:core:ipc` holds the contract, never a caller. No Compose, no ViewModel.
- Package names stay where they are. Only Gradle modules move, because the
  widget receivers and the AIDL component names are already on installed
  devices.
- Anything that needs `R` or a `Note` is not a `:core` module.
- `compileSdk`, `minSdk` and the Java level live in `build-logic`, not in each
  module.
