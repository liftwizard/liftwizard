default_mvn := env('MVN_BINARY', "mvn")
default_target := env('MVN_TARGET', "verify")
default_flags := env('MVN_FLAGS', "--threads 2C")
skip_tests_flags := default_flags + " -DskipTests"
rewrite_flags := "--threads 2C -DskipTests -DskipLiftwizardRewriteModule"
rewrite_project_exclusions := "!liftwizard-generator-plugins/liftwizard-generator-rewrite,!liftwizard-generator-plugins/liftwizard-generator-rewrite-plugin"
rewrite_projects := "--projects '" + rewrite_project_exclusions + "'"

default_verify_profiles := env('MVN_VERIFY_PROFILES', "spotless-preserve-cache,errorprone-strict,maven-enforcer-plugin,maven-dependency-plugin,maven-javadoc-plugin")
default_checkstyle_profiles := env('MVN_CHECKSTYLE_PROFILES', "checkstyle-semantics,checkstyle-semantics-strict")
default_spotless_profiles := env('MVN_SPOTLESS_PROFILES', "spotless-apply,spotless-formats,spotless-java,spotless-java-unused-imports,spotless-java-cleanthat,spotless-sql,spotless-pom")
default_profiles := env('MVN_PROFILES', "--activate-profiles " + default_verify_profiles + "," + default_checkstyle_profiles + "," + default_spotless_profiles)

# Install the build plugins the reactor needs on its own plugin classpath
_install-build-plugins MVN=default_mvn:
    #!/usr/bin/env bash
    set -uo pipefail

    # Same guard as the `mvn` recipe below. `just` runs dependencies before the recipe
    # body, so without this a skipped commit would still pay for the bootstrap install.
    # Output is dropped because the `mvn` body prints the identical message.
    if command -v should-skip-commit >/dev/null 2>&1 && should-skip-commit HEAD >/dev/null 2>&1; then
        exit 0
    fi

    just _run "{{ ANSI_GRAY }}{{ MVN }}{{ ANSI_DEFAULT }} {{ ANSI_GRAY }}{{ skip_tests_flags }}{{ ANSI_DEFAULT }} {{ ANSI_GREEN }}install{{ ANSI_DEFAULT }} --projects liftwizard-generator-plugins/liftwizard-generator-reladomo-code-plugin,liftwizard-utility/liftwizard-checkstyle,liftwizard-utility/liftwizard-rewrite --also-make"

# Run `mvn` with configurable target, profiles, and flags
[arg("MVN", long="mvn", help="Maven binary to use")]
[arg("TARGET", long="target", help="Maven target/phase to run")]
[arg("PROFILES", long="profiles", help="Maven profile activation string")]
mvn MVN=default_mvn TARGET=default_target PROFILES=default_profiles *FLAGS=default_flags: (_install-build-plugins MVN)
    #!/usr/bin/env bash
    set -uo pipefail

    if command -v should-skip-commit >/dev/null 2>&1 && should-skip-commit HEAD; then
        exit 0
    fi

    # Set colors based on whether values match defaults
    if [ "{{ MVN }}" = "{{ default_mvn }}" ]; then MVN_COLOR="{{ ANSI_GRAY }}"; else MVN_COLOR="{{ ANSI_MAGENTA }}"; fi
    if [ "{{ TARGET }}" = "{{ default_target }}" ]; then TARGET_COLOR="{{ ANSI_GRAY }}"; else TARGET_COLOR="{{ ANSI_GREEN }}"; fi
    if [ "{{ PROFILES }}" = "{{ default_profiles }}" ]; then PROFILES_COLOR="{{ ANSI_GRAY }}"; else PROFILES_COLOR="{{ ANSI_BLUE }}"; fi
    if [ "{{ FLAGS }}" = "{{ default_flags }}" ]; then FLAGS_COLOR="{{ ANSI_GRAY }}"; else FLAGS_COLOR="{{ ANSI_MAGENTA }}"; fi

    just _run "${MVN_COLOR}{{ MVN }}{{ ANSI_DEFAULT }} ${TARGET_COLOR}{{ TARGET }}{{ ANSI_DEFAULT }} ${FLAGS_COLOR}{{ FLAGS }}{{ ANSI_DEFAULT }} ${PROFILES_COLOR}{{ PROFILES }}{{ ANSI_DEFAULT }}"

    EXIT_CODE=$?
    if [ $EXIT_CODE -eq 0 ]; then
        exit 0
    fi

    DIRECTORY=$(basename $(pwd))
    COMMIT_MESSAGE=$(git log --format=%B -n 1 HEAD)

    MESSAGE="Failed in directory ${DIRECTORY} on commit: '${COMMIT_MESSAGE}' with exit code ${EXIT_CODE}"
    {{ echo_command }} "$MESSAGE"
    exit $EXIT_CODE

# clean ~/.m2 with `rm -rf ~/.m2/repository/...`
_clean-m2:
    #!/usr/bin/env bash
    set -uo pipefail
    just _run "rm -rf ~/.m2/repository/{{ ANSI_YELLOW }}{{ group_id_with_slashes }}{{ ANSI_DEFAULT }}/**/*-SNAPSHOT"
    exit 0

# `mvn clean`
@_clean-maven MVN=default_mvn *FLAGS=default_flags: && (mvn MVN "clean" "--activate-profiles spotless-preserve-cache" FLAGS)
    just _run "git clean --quiet --force -dx release.properties **/pom.xml.releaseBackup"

# `mvn verify` without tests
[arg("MVN", long="mvn", help="Maven binary to use")]
compile MVN=default_mvn: (mvn MVN "verify" "" skip_tests_flags)

# `mvn verify` with tests
[arg("MVN", long="mvn", help="Maven binary to use")]
test MVN=default_mvn *FLAGS="": (mvn MVN "verify" "" (default_flags + " " + FLAGS))

# `mvn verify` with tests and rerecord profile
[arg("MVN", long="mvn", help="Maven binary to use")]
test-rerecord MVN=default_mvn: (mvn MVN "verify" "--activate-profiles rerecord" default_flags)

# `mvn install`
[arg("MVN", long="mvn", help="Maven binary to use")]
install MVN=default_mvn: (mvn MVN "install" "" skip_tests_flags)

# `mvn` with enforcer plugin
[arg("MVN", long="mvn", help="Maven binary to use")]
enforcer MVN=default_mvn: (mvn MVN "verify" "--activate-profiles maven-enforcer-plugin" skip_tests_flags)

# `mvn` with dependency plugin
[arg("MVN", long="mvn", help="Maven binary to use")]
dependency MVN=default_mvn: (mvn MVN "verify" "--activate-profiles maven-dependency-plugin" skip_tests_flags)

# `mvn` with javadoc plugin
[arg("MVN", long="mvn", help="Maven binary to use")]
javadoc MVN=default_mvn: (mvn MVN "verify" "--activate-profiles maven-javadoc-plugin" skip_tests_flags)

# Every module's tests append to this one file, so each module's report also counts code tested from other modules
jacoco_data_file := justfile_directory() + "/target/jacoco.exec"

# `mvn` with jacoco plugin for code coverage
[arg("MVN", long="mvn", help="Maven binary to use")]
coverage MVN=default_mvn: (mvn MVN "verify" "--activate-profiles jacoco-maven-plugin" (default_flags + " -Djacoco.destFile=" + jacoco_data_file)) (mvn MVN "verify" "--activate-profiles jacoco-maven-plugin" (skip_tests_flags + " -Djacoco.dataFile=" + jacoco_data_file))

# `mvn` with errorprone
[arg("MVN", long="mvn", help="Maven binary to use")]
errorprone MVN=default_mvn: (mvn MVN "verify" "--activate-profiles errorprone" skip_tests_flags)

# `mvn` with errorprone-strict
[arg("MVN", long="mvn", help="Maven binary to use")]
errorprone-strict MVN=default_mvn: (mvn MVN "verify" "--activate-profiles errorprone,errorprone-strict" skip_tests_flags)

# `mvn` with errorprone-patch to generate auto-fixes
[arg("MVN", long="mvn", help="Maven binary to use")]
errorprone-patch MVN=default_mvn: (mvn MVN "verify" (rewrite_projects + " --activate-profiles errorprone,errorprone-patch") skip_tests_flags)

# `mvn` with spotbugs
[arg("MVN", long="mvn", help="Maven binary to use")]
spotbugs MVN=default_mvn: (mvn MVN "verify" "--activate-profiles spotbugs-maven-plugin" skip_tests_flags)

# `mvn checkstyle:check` with the given profile
[arg("MVN", long="mvn", help="Maven binary to use")]
[arg("PROFILE", long="profile", help="Checkstyle profile name")]
[arg("FAIL_ON_VIOLATION", long="warn", value="false", help="Warn without failing")]
checkstyle-profile PROFILE FAIL_ON_VIOLATION="true" MVN="mvn": (mvn MVN "checkstyle:check" ("--activate-profiles " + PROFILE) (default_flags + " -Dcheckstyle.failOnViolation=" + FAIL_ON_VIOLATION))

# Run checkstyle with all profiles
[arg("MVN", long="mvn", help="Maven binary to use")]
[arg("FAIL_ON_VIOLATION", long="warn", value="false", help="Warn without failing")]
checkstyle FAIL_ON_VIOLATION="true" MVN="mvn": (checkstyle-profile "checkstyle-semantics" FAIL_ON_VIOLATION MVN) (checkstyle-profile "checkstyle-formatting" FAIL_ON_VIOLATION MVN) (checkstyle-profile "checkstyle-semantics-strict" FAIL_ON_VIOLATION MVN) (checkstyle-profile "checkstyle-formatting-strict" FAIL_ON_VIOLATION MVN)

# spotless
[arg("MVN", long="mvn", help="Maven binary to use")]
[arg("NAME", long="name", help="Spotless formatter name")]
spotless NAME MVN=default_mvn: (mvn MVN "spotless:apply" ("--projects '!liftwizard-maven-build/liftwizard-minimal-parent' --activate-profiles spotless-apply,spotless-" + NAME) default_flags)

# spotless-all
[arg("MVN", long="mvn", help="Maven binary to use")]
spotless-all MVN=default_mvn: (mvn MVN "spotless:apply" ("--projects '!liftwizard-maven-build/liftwizard-minimal-parent' --activate-profiles " + default_spotless_profiles) default_flags)

# `mvn` with reproducible build check
[arg("MVN", long="mvn", help="Maven binary to use")]
reproducible MVN=default_mvn: (mvn MVN "verify artifact:check-buildplan" "" skip_tests_flags)

# Build the source-available OpenRewrite recipe modules into ~/.m2
build-openrewrite-recipes:
    .github/actions/openrewrite-recipes/build-openrewrite-recipes.sh

# `mvn` rewrite dry run
[arg("MVN", long="mvn", help="Maven binary to use")]
rewrite-dry-run MVN=default_mvn: build-openrewrite-recipes (mvn MVN "org.openrewrite.maven:rewrite-maven-plugin:dryRun" (rewrite_projects + " --activate-profiles rewrite-maven-plugin,rewrite-maven-plugin-dryRun") rewrite_flags)

# `mvn` rewrite run
[arg("MVN", long="mvn", help="Maven binary to use")]
rewrite-run MVN=default_mvn: clean build-openrewrite-recipes (mvn MVN "org.openrewrite.maven:rewrite-maven-plugin:run" (rewrite_projects + " --activate-profiles rewrite-maven-plugin") rewrite_flags)

# `mvn` with rewrite-maven-plugin for single recipe
[arg("MVN", long="mvn", help="Maven binary to use")]
[arg("RECIPE", long="recipe", help="OpenRewrite recipe class name")]
rewrite RECIPE MVN=default_mvn: build-openrewrite-recipes (mvn MVN "org.openrewrite.maven:rewrite-maven-plugin:run" ("--projects '" + rewrite_project_exclusions + ",!liftwizard-example' --activate-profiles rewrite-maven-plugin -Drewrite.activeRecipes=" + RECIPE) rewrite_flags)

# display available updates (dependencies, plugins, properties)
@display-updates:
    just _run "mvn {{ ANSI_MAGENTA }}--threads 1{{ ANSI_DEFAULT }} versions:display-dependency-updates versions:display-plugin-updates versions:display-property-updates"

# `mvn dependency:tree`
@dependency-tree:
    just _run "mvn {{ ANSI_MAGENTA }}--threads 1{{ ANSI_DEFAULT }} dependency:tree"

# `mvn buildplan-list`
@buildplan-list:
    just _run "mvn {{ ANSI_MAGENTA }}--threads 1{{ ANSI_DEFAULT }} buildplan:list"

# `mvn buildplan-list-phase`
@buildplan-list-phase:
    just _run "mvn {{ ANSI_MAGENTA }}--threads 1{{ ANSI_DEFAULT }} buildplan:list-phase"

# `mvn wrapper:wrapper`
[arg("VERSION", long="version", help="Version to use")]
@wrapper VERSION:
    just _run "mvn {{ ANSI_MAGENTA }}--threads 1{{ ANSI_DEFAULT }} wrapper:wrapper -Dmaven={{ ANSI_YELLOW }}{{ VERSION }}{{ ANSI_DEFAULT }}"

# Trigger GitHub Actions release workflow
[group('release')]
release:
    #!/usr/bin/env bash
    set -Eeuo pipefail

    just _run "git checkout {{ ANSI_BRIGHT_RED }}{{ ANSI_BOLD }}{{ upstream_remote }}/{{ upstream_branch }}{{ ANSI_NORMAL }}"

    current_branch=$(git rev-parse --abbrev-ref HEAD)
    if [ "$current_branch" = "HEAD" ]; then
        current_ref="detached at $(git rev-parse --short HEAD)"
    else
        current_ref="$current_branch"
    fi
    if [ "$current_branch" != "{{ upstream_branch }}" ]; then
        echo "⚠️  Not on {{ ANSI_YELLOW }}{{ upstream_branch }}{{ ANSI_DEFAULT }} branch (currently on {{ ANSI_RED }}${current_ref}{{ ANSI_DEFAULT }})"
        read -p "Continue anyway? [y/N] " -n 1 -r
        echo
        [[ $REPLY =~ ^[Yy]$ ]] || exit 1
    fi
    local_sha=$(git rev-parse HEAD)
    remote_sha=$(git rev-parse {{ upstream_remote }}/{{ upstream_branch }})
    if [ "$local_sha" != "$remote_sha" ]; then
        echo "⚠️  Local {{ ANSI_YELLOW }}{{ upstream_branch }}{{ ANSI_DEFAULT }} is not up to date with {{ ANSI_YELLOW }}{{ upstream_remote }}/{{ upstream_branch }}{{ ANSI_DEFAULT }}"
        echo "   Local:  ${local_sha}"
        echo "   Remote: ${remote_sha}"
        read -p "Continue anyway? [y/N] " -n 1 -r
        echo
        [[ $REPLY =~ ^[Yy]$ ]] || exit 1
    fi

    CURRENT_VERSION=$(mvn help:evaluate -Dexpression=project.version -q -DforceStdout)

    if [[ $CURRENT_VERSION =~ ([0-9]+)\.([0-9]+)\.([0-9]+)-SNAPSHOT ]]; then
        MAJOR="${BASH_REMATCH[1]}"
        MINOR="${BASH_REMATCH[2]}"
        PATCH="${BASH_REMATCH[3]}"
        RELEASE_VERSION="$MAJOR.$MINOR.$PATCH"
        NEXT_VERSION="$MAJOR.$MINOR.$((PATCH + 1))-SNAPSHOT"
    else
        echo "❌ Could not parse version: ${CURRENT_VERSION}"
        exit 1
    fi

    echo "📦 Current version: {{ ANSI_YELLOW }}${CURRENT_VERSION}{{ ANSI_DEFAULT }}"
    echo "🏷️  Release version: {{ ANSI_GREEN }}${RELEASE_VERSION}{{ ANSI_DEFAULT }}"

    read -p "Enter next version (default: {{ ANSI_YELLOW }}$NEXT_VERSION{{ ANSI_DEFAULT }}): " INPUT_VERSION
    NEXT_VERSION=${INPUT_VERSION:-$NEXT_VERSION}

    just _run "gh workflow run {{ ANSI_YELLOW }}release.yml{{ ANSI_DEFAULT }} --field next-version={{ ANSI_YELLOW }}${NEXT_VERSION}{{ ANSI_DEFAULT }}"
    just _run "sleep {{ ANSI_YELLOW }}2{{ ANSI_DEFAULT }}"
    run_id=$(gh run list --workflow=release.yml --limit 1 --json databaseId --jq '.[0].databaseId')
    just _run "gh run watch {{ ANSI_YELLOW }}${run_id}{{ ANSI_DEFAULT }}"

# `mvn deploy`
[arg("MVN", long="mvn", help="Maven binary to use")]
deploy MVN="mvn": (mvn MVN "deploy" "--activate-profiles maven-central-deploy,deploy,maven-javadoc-plugin" "")
