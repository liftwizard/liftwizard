# Liftwizard

![Maven Central](https://img.shields.io/maven-central/v/io.liftwizard/liftwizard)
![GitHub](https://img.shields.io/github/license/liftwizard/liftwizard)
[![Build](https://github.com/liftwizard/liftwizard/actions/workflows/push.yml/badge.svg)](https://github.com/liftwizard/liftwizard/actions/workflows/push.yml)
[![Reproducible Builds](https://img.shields.io/badge/Reproducible_Builds-ok-green?labelColor=blue)](https://github.com/jvm-repo-rebuild/reproducible-central#io.liftwizard:liftwizard)

![GitHub repo size](https://img.shields.io/github/repo-size/liftwizard/liftwizard)
![GitHub code size in bytes](https://img.shields.io/github/languages/code-size/liftwizard/liftwizard)

Liftwizard is a collection of bundles and add-ons for [Dropwizard](https://www.dropwizard.io/), the Java framework for writing web services.

There are very few dependencies between the bundles, so you can pick and choose the ones you want.

## Module groups

The bundles can be loosely grouped into categories.

- Dropwizard configuration and bundles
- Jackson JSON serialization/deserialization
- Servlet client/server logging
- [Reladomo](https://github.com/goldmansachs/reladomo) ORM integration for Dropwizard
- JUnit 4 and JUnit 5 test utilities

## Development

- `just verify` installs the pinned tools, runs `just test-problem-matchers`, and runs the full Maven build with tests, Checkstyle, and the auto-formatters. `just precommit` is a deprecated alias.
- `just mise` installs the tool versions pinned in `.mise/config.toml`.
- `just clean` runs `mvn clean`, deletes Maven release leftovers, and removes Liftwizard SNAPSHOT artifacts from `~/.m2`.
- `just markdownlint` lints and fixes Markdown files.
- `just test-problem-matchers` runs the Node tests in `.github/` that check the slf4j problem matcher and the workflows' Maven cache keys.

## Documentation

See the full docs at <https://liftwizard.io/docs/>
