# Library loading test cases: error detection

The library-loading cases with only error files: no valid model, so only
`:language` checks them, by `LibraryLoadingTest`, together with the cases in
[`:test-resources`](../../../../../../test-resources/src/main/resources/testModels/library-loading/README.md).
The conventions, the semantics assumed and the meaning of the markers and of
`expected.constraints` are described there.

| Case | Tests | Expected |
|---|---|---|
| `missing_library` | dependency not found | semantic error |
| `not_in_scope_without_union` | a library loaded in the run but not unioned is not in scope | semantic error |
| `dependency_is_one_way` | a library cannot use what its dependent declares | semantic error |
| `self_dependency` | library depends on itself | semantic error |
| `cycle` | A depends on B depends on A | semantic error (both) |
| `broken_dependency` | dependency has a syntax error; what of it builds is still used | syntax error + semantic error |
