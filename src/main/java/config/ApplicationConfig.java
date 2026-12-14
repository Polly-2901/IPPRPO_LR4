package config;

import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.Set;

public class ApplicationConfig {
    private static final Logger logger = LoggerFactory.getLogger(ApplicationConfig.class);

    public static final String SYS_PROP_CONFIG = "app.config";
    public static final String ENV_VAR_CONFIG = "APP_CONFIG";
    public static final String ENV_VAR_RENEWAL_TOKEN = "RENEWAL_ACCESS_TOKEN";

    private static final Set<String> SUPPORTED_ENVIRONMENTS = Set.of("dev", "test");
    private static final String DEFAULT_LOGGING_LEVEL = "INFO";

    private final String environment;
    private final int maxBooksPerReader;
    private final int loanPeriodDays;
    private final String loggingLevel;
    private final String renewalAccessToken;

    public ApplicationConfig(String environment,
                             int maxBooksPerReader,
                             int loanPeriodDays,
                             String loggingLevel,
                             String renewalAccessToken) {
        this.environment = validateEnvironment(environment);
        this.maxBooksPerReader = validatePositiveInt(maxBooksPerReader, "max.books.per.reader");
        this.loanPeriodDays = validatePositiveInt(loanPeriodDays, "loan.period.days");
        this.loggingLevel = StringUtils.isBlank(loggingLevel) ? DEFAULT_LOGGING_LEVEL : loggingLevel.trim();
        this.renewalAccessToken = renewalAccessToken;
    }

    /**
     * Resolves the configuration file path with priority:
     * 1) System property -Dapp.config=...
     * 2) Environment variable APP_CONFIG=...
     */
    public static ApplicationConfig loadDefault() {
        String configPath = System.getProperty(SYS_PROP_CONFIG);
        if (StringUtils.isBlank(configPath)) {
            configPath = System.getenv(ENV_VAR_CONFIG);
        }
        return loadFromFile(configPath);
    }

    public static ApplicationConfig loadFromFile(String configPath) {
        if (StringUtils.isBlank(configPath)) {
            String msg = "Configuration file path is not specified. Provide -D"
                    + SYS_PROP_CONFIG + "=<path> or environment variable " + ENV_VAR_CONFIG;
            logger.error(msg);
            throw new ConfigurationException(msg);
        }

        Path path = Path.of(configPath.trim());
        if (!Files.exists(path) || !Files.isRegularFile(path)) {
            String msg = "Configuration file not found: " + path.toAbsolutePath();
            logger.error(msg);
            throw new ConfigurationException(msg);
        }

        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(path)) {
            properties.load(input);
        } catch (IOException e) {
            String msg = "Failed to read configuration file: " + path.toAbsolutePath();
            logger.error(msg, e);
            throw new ConfigurationException(msg, e);
        }

        String env = getRequiredString(properties, "app.environment");
        String validatedEnv = validateEnvironment(env);

        int maxBooks = getRequiredPositiveInt(properties, "max.books.per.reader");
        int loanDays = getRequiredPositiveInt(properties, "loan.period.days");

        String logLevel = properties.getProperty("logging.level");
        if (StringUtils.isBlank(logLevel)) {
            logLevel = DEFAULT_LOGGING_LEVEL;
            logger.info("Optional parameter logging.level is not set, using default value: {}", logLevel);
        } else {
            logLevel = logLevel.trim();
        }

        // Read secret only from environment variable (injected via Jenkins Credentials)
        String secretToken = System.getenv(ENV_VAR_RENEWAL_TOKEN);

        logger.info(
                "Configuration loaded successfully [environment={}, max.books.per.reader={}, "
                        + "loan.period.days={}, logging.level={}, secretConfigured={}]",
                validatedEnv, maxBooks, loanDays, logLevel, StringUtils.isNotBlank(secretToken));

        return new ApplicationConfig(validatedEnv, maxBooks, loanDays, logLevel, secretToken);
    }

    private static String getRequiredString(Properties props, String key) {
        String value = props.getProperty(key);
        if (StringUtils.isBlank(value)) {
            String msg = "Missing or empty required configuration parameter: " + key;
            logger.error("Configuration rejected: {}", msg);
            throw new ConfigurationException(msg);
        }
        return value.trim();
    }

    private static int getRequiredPositiveInt(Properties props, String key) {
        String rawValue = getRequiredString(props, key);
        int parsed;
        try {
            parsed = Integer.parseInt(rawValue);
        } catch (NumberFormatException e) {
            String msg = "Parameter '" + key + "' must be an integer, got: '" + rawValue + "'";
            logger.error("Configuration rejected: {}", msg);
            throw new ConfigurationException(msg, e);
        }
        return validatePositiveInt(parsed, key);
    }

    private static int validatePositiveInt(int value, String key) {
        if (value <= 0) {
            String msg = "Parameter '" + key + "' must be greater than 0, got: " + value;
            logger.error("Configuration rejected: {}", msg);
            throw new ConfigurationException(msg);
        }
        return value;
    }

    private static String validateEnvironment(String env) {
        if (StringUtils.isBlank(env) || !SUPPORTED_ENVIRONMENTS.contains(env.trim())) {
            String msg = "Unsupported environment app.environment='" + env
                    + "'. Allowed values: " + SUPPORTED_ENVIRONMENTS;
            logger.error("Configuration rejected: {}", msg);
            throw new ConfigurationException(msg);
        }
        return env.trim();
    }

    public String getEnvironment() {
        return environment;
    }

    public int getMaxBooksPerReader() {
        return maxBooksPerReader;
    }

    public int getLoanPeriodDays() {
        return loanPeriodDays;
    }

    public String getLoggingLevel() {
        return loggingLevel;
    }

    public String getRenewalAccessToken() {
        return renewalAccessToken;
    }
}
