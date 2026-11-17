package fr.kaplas.parkandsee.acceptation;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectClasspathResource;
import org.junit.platform.suite.api.Suite;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME;

/**
 * Tests d'acceptation : chaque fichier de src/test/resources/features reprend les critères d'acceptation d'une user
 * story (Gherkin en français) et les exécute contre la vraie API. Lancés par ./mvnw test, avec les autres tests.
 * Rapport lisible : target/cucumber.html.
 */
@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("features")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "fr.kaplas.parkandsee.acceptation")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "pretty, html:target/cucumber.html")
public class RunCucumberTest {
}
