Dropwizard's configuration is specified in yaml by default. While yaml has nice properties, you may prefer json or some other format.

Dropwizard's [documentation](https://www.dropwizard.io/en/latest/manual/core.html#configuration) claims:

> If your configuration file doesn't end in .yml or .yaml, Dropwizard tries to parse it as a JSON file.

This is easily disproved by renaming example.yml to example.json and trying to run the application. It will incorrectly start without error.

Since json syntax is a subset of yml syntax, you can go ahead and convert your configuration file to json without changing the file extension from yaml or yml. However, this approach doesn't prevent you from accidentally using yaml syntax.

# Configuration through json5 instead of yaml

You can change your application to use json for its configuration using `JsonConfigurationFactoryFactory`.

```java
@Override
public void initialize(Bootstrap<HelloWorldConfiguration> bootstrap) {
    bootstrap.setConfigurationFactoryFactory(new JsonConfigurationFactoryFactory<>());
    // ...
}
```

`JsonConfigurationFactoryFactory` uses json5 syntax by default, using optional features in Jackson. So you'll still be able to include comments inside your configuration files.

After adding the bundle, you'll have to convert your configuration files to json5 and rename them. So `example.yml` becomes `example.json5`. Configuration files used in `DropwizardAppRule` / `DropwizardAppExtension` tests must be converted as well. So `src/test/resources/test-example.yml` becomes `src/test/resources/test-example.json5`

# Adding the dependency

`JsonConfigurationFactoryFactory` lives in the `liftwizard-configuration-factory-json` module.

```xml
<dependency>
    <groupId>io.liftwizard</groupId>
    <artifactId>liftwizard-configuration-factory-json</artifactId>
</dependency>
```

# Layering an overlay onto a base configuration

Dropwizard has no way to include or merge configuration files. When two configuration files differ in only a few values, such as a handful of logger levels, `OverlayConfigurationSourceProvider` lets one file extend the other instead of copying it.

```java
@Override
public void initialize(Bootstrap<HelloWorldConfiguration> bootstrap) {
    bootstrap.setConfigurationFactoryFactory(new JsonConfigurationFactoryFactory<>());
    bootstrap.setConfigurationSourceProvider(
        new OverlayConfigurationSourceProvider(
            bootstrap.getConfigurationSourceProvider(),
            bootstrap.getObjectMapper()));
    // ...
}
```

An overlay names its base file in a top-level `extends` field and lists only the values it changes. The `extends` path may be absolute, or relative to the overlay file's directory.

```json5
{
	extends: "config.json5",
	logging:
	{
		loggers:
		{
			"com.gs.fw.common.mithra.sqllogs": "INFO",
		},
	},
}
```

- The overlay is deep-merged onto the base. Arrays, scalars, and nulls in the overlay replace the base's value.
- A base file may itself extend another file.

Add `OverlayConfigurationSourceProvider` before bundles that wrap the configuration source provider, such as `EnvironmentConfigBundle`, so that environment variable substitution applies to the merged configuration.

`OverlayConfigurationSourceProvider` lives in the `liftwizard-configuration-factory-json` module, with `JsonConfigurationFactoryFactory`.
