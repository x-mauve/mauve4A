# Contributing

## Branches and remotes

* `mauve-X.Y` (for example `mauve-0.5`) is the main branch for the current
  release line. All development happens there.
* `master` only gets a merge from `mauve-X.Y` when a release ships.
* Direct commits to `mauve-X.Y` or `master` aren't welcome. Make your changes
  on a separate branch and open a pull request into the current `mauve-X.Y`.
* `origin` is this repository: `https://github.com/x-mauve/mauve4A.git`.
* `upstream` is the original project: `https://github.com/exteraless/exteraless.git`, branch `main`.

After cloning, add the upstream remote:

```bash
git remote add upstream https://github.com/exteraless/exteraless.git
```

## Syncing with upstream

1. Start with a clean working tree and an up-to-date `mauve-X.Y`:

    ```bash
    git switch mauve-X.Y
    git pull origin mauve-X.Y
    git fetch upstream
    ```

2. See what's new:

    ```bash
    git log --oneline mauve-X.Y..upstream/main
    ```

3. Merge the changes on a separate branch:

    ```bash
    git switch -c sync/upstream-$(date +%F)
    git merge upstream/main
    ```

    Use merge, not rebase: the `mauve-X.Y` history is already published, and a
    merge keeps it intact without rewriting.

4. Resolve conflicts. They usually show up where mauve differs from upstream,
   and in those places you should keep the mauve version:

    * the `org.xchunk.mauve` package name in `gradle.properties`, `AndroidManifest.xml`,
      `res/xml/*.xml`, and `google-services.json`;
    * the `mauve` name in the string resources in `res/values*/strings*.xml`;
    * the `@mauveApp` channel, the repository links, and `REPO` in `GitHubUpdater`;
    * the badge server address and bot in `TMessagesProj/build.gradle`;
    * the icons in `res/drawable/exteraless_icon*.xml`.

    Rename any new strings where upstream uses `exteraless` to `mauve`. You can
    find them like this:

    ```bash
    grep -rn ">[^<]*exteraless" TMessagesProj/src/main/res/values*/strings*.xml
    grep -rn "com\.exteraless\.app\|exteraless/exteraless" TMessagesProj gradle.properties
    ```

5. Update the submodules and check that the build works:

    ```bash
    git submodule update --init --recursive --depth=1
    ./gradlew :TMessagesProj:assembleDebug
    ```

6. Push the branch and open a pull request into `mauve-X.Y`:

    ```bash
    git push -u origin sync/upstream-$(date +%F)
    ```

## Commits

* One commit, one logical change.
* Write commit messages and code comments in American English.
* Don't commit `local.properties` or signing keys.
* Every commit must raise `MAUVE_VERSION_CODE` by `1`.
