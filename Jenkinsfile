pipeline {
    agent any

    parameters {
        choice(
            name: 'APP_ENV',
            choices: ['dev', 'test'],
            description: 'Select environment for application verification and execution (dev or test)'
        )
    }

    environment {
        CONFIG_FILE = "config/${params.APP_ENV}.properties"
        MVN_CMD = '"C:\\Program Files\\Intellij IDEA\\plugins\\maven\\lib\\maven3\\bin\\mvn.cmd"'
    }

    stages {
        stage('Validate Environment Parameter') {
            steps {
                script {
                    if (!(params.APP_ENV in ['dev', 'test'])) {
                        error("Unsupported environment: ${params.APP_ENV}. Only dev or test are allowed.")
                    }
                    echo "Selected environment: ${params.APP_ENV}, configuration file: ${env.CONFIG_FILE}"
                }
            }
        }

        stage('Checkout') {
            steps {
                checkout scm
            }
        }

        stage('Build') {
            steps {
                bat '%MVN_CMD% clean compile'
            }
        }

        stage('Static Analysis') {
            steps {
                bat '%MVN_CMD% checkstyle:check'
            }
        }

        stage('Tests') {
            steps {
                // Pass selected config file to tests and inject dummy secret via Jenkins Credentials
                withCredentials([string(credentialsId: 'library-renewal-token', variable: 'RENEWAL_ACCESS_TOKEN')]) {
                    bat "%MVN_CMD% test -Dapp.config=${env.CONFIG_FILE}"
                }
            }
        }

        stage('Package') {
            steps {
                bat '%MVN_CMD% package -DskipTests'
            }
        }

        stage('Verify Configuration & Run Demo') {
            steps {
                // Securely pass test secret from Jenkins Credentials without printing it to console
                withCredentials([string(credentialsId: 'library-renewal-token', variable: 'RENEWAL_ACCESS_TOKEN')]) {
                    bat "%MVN_CMD% exec:java -Dexec.mainClass=org.example.Main -Dapp.config=${env.CONFIG_FILE} -Dapp.demo=true"
                }
            }
        }
    }
}
