"""Print the OpenRewrite recipe modules that have to be built from source, one artifactId:version per line, dependencies first.

The starting point is every org.openrewrite.recipe dependency of rewrite-maven-plugin in the effective POMs given as arguments. From there it follows the dependencies in each module's official POM on the Code Genome Project. A module has to be built when its jar is missing from Maven Central and Code Genome refuses it, which Code Genome does for every module under the Moderne Source Available License, even for versions that are also on Maven Central.

Credentials come from the CODEGENOME_USERNAME and CODEGENOME_TOKEN environment variables.

With --resolution-file PATH as the first arguments, the result is stored in that file and reused, without any request, for as long as the plugin's dependencies stay the same.
"""

import os
import subprocess
import sys
import xml.etree.ElementTree as ElementTree

CENTRAL_URL = "https://repo.maven.apache.org/maven2/org/openrewrite/recipe"
CODEGENOME_URL = "https://artifacts.codegenomeproject.org/maven/org/openrewrite/recipe"
NAMESPACE = {"m": "http://maven.apache.org/POM/4.0.0"}


def curl(*arguments):
    # The credentials go through stdin so that they never appear in the process list. curl does not send them on to the storage host that Code Genome redirects to.
    config = 'user = "{}:{}"\n'.format(os.environ["CODEGENOME_USERNAME"], os.environ["CODEGENOME_TOKEN"])
    result = subprocess.run(["curl", "--silent", "--show-error", "--config", "-", *arguments], input=config, capture_output=True, text=True)
    if result.returncode != 0:
        sys.exit(f"curl {' '.join(arguments)} failed with exit code {result.returncode}: {result.stderr.strip()}")
    return result.stdout


def on_central(artifact_id, version):
    status = subprocess.run(["curl", "--silent", "--show-error", "--head", "--output", "/dev/null", "--write-out", "%{http_code}", f"{CENTRAL_URL}/{artifact_id}/{version}/{artifact_id}-{version}.jar"], capture_output=True, text=True, check=True).stdout
    if status not in ("200", "404"):
        sys.exit(f"Unexpected HTTP {status} from Maven Central for {artifact_id}:{version}")
    return status == "200"


def refused_by_codegenome(base, artifact_id, version):
    # Code Genome refuses the jars of modules under the Moderne Source Available License with 403, and redirects to the others with 302. Anything else, like a 404 for a release whose jar is not published yet, would leave the module out of the build and fail later where it is compiled against.
    status = curl("--output", "/dev/null", "--write-out", "%{http_code}", f"{base}.jar")
    if status not in ("200", "302", "403"):
        sys.exit(f"Unexpected HTTP {status} from Code Genome for {artifact_id}:{version}")
    return status == "403"


def recipe_dependencies(element):
    for dependency in element.findall("m:dependencies/m:dependency", NAMESPACE):
        scope = dependency.findtext("m:scope", namespaces=NAMESPACE)
        if dependency.findtext("m:groupId", namespaces=NAMESPACE) == "org.openrewrite.recipe" and scope in (None, "compile", "runtime"):
            yield dependency.findtext("m:artifactId", namespaces=NAMESPACE), dependency.findtext("m:version", namespaces=NAMESPACE)


def plugin_recipes(effective_pom):
    root = ElementTree.parse(effective_pom).getroot()
    for plugin in root.iter("{%s}plugin" % NAMESPACE["m"]):
        if plugin.findtext("m:artifactId", namespaces=NAMESPACE) == "rewrite-maven-plugin":
            yield from recipe_dependencies(plugin)


def read_resolution(resolution_file, header):
    if resolution_file is None or not os.path.exists(resolution_file):
        return None
    with open(resolution_file) as file:
        lines = file.read().splitlines()
    if not lines or lines[0] != header:
        return None
    return lines[1:]


def write_resolution(resolution_file, header, modules):
    if resolution_file is None:
        return
    os.makedirs(os.path.dirname(resolution_file), exist_ok=True)
    with open(resolution_file, "w") as file:
        file.write("\n".join([header, *modules]) + "\n")


def main():
    arguments = sys.argv[1:]
    resolution_file = None
    if arguments[:1] == ["--resolution-file"]:
        resolution_file = arguments[1]
        arguments = arguments[2:]

    plugin_modules = sorted({recipe for effective_pom in arguments for recipe in plugin_recipes(effective_pom)})

    # A released version never changes, so the answer for the same plugin dependencies is reused instead of asking Maven Central and Code Genome again. Central answers HTTP 429 when every job of every build asks.
    header = "# " + " ".join(f"{artifact_id}:{version}" for artifact_id, version in plugin_modules)
    resolution = read_resolution(resolution_file, header)
    if resolution is not None:
        for module in resolution:
            print(module)
        return

    ordered = []
    visited = set()

    def visit(module):
        if module in visited:
            return
        visited.add(module)
        artifact_id, version = module
        base = f"{CODEGENOME_URL}/{artifact_id}/{version}/{artifact_id}-{version}"
        pom = ElementTree.fromstring(curl("--fail", "--location", f"{base}.pom"))
        for dependency in recipe_dependencies(pom):
            visit(dependency)
        if not on_central(artifact_id, version) and refused_by_codegenome(base, artifact_id, version):
            ordered.append(module)

    for module in plugin_modules:
        visit(module)
    modules = [f"{artifact_id}:{version}" for artifact_id, version in ordered]
    write_resolution(resolution_file, header, modules)
    for module in modules:
        print(module)


main()
