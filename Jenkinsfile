pipeline {
    agent any

    parameters {
        choice(
            name: 'APP_ENV',
            choices: ['dev', 'test'],
            description: 'Выберите окружение для проверки и запуска приложения (dev или test)'
        )
    }

    environment {
        CONFIG_FILE = "config/${params.APP_ENV}.properties"
    }

    stages {
        stage('Validate Environment Parameter') {
            steps {
                script {
                    if (!(params.APP_ENV in ['dev', 'test'])) {
                        error("Неподдерживаемое окружение: ${params.APP_ENV}. Допустимы только dev или test.")
                    }
                    echo "Выбрано окружение: ${params.APP_ENV}, файл конфигурации: ${env.CONFIG_FILE}"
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
                bat 'mvn clean compile'
            }
        }

        stage('Static Analysis') {
            steps {
                bat 'mvn checkstyle:check'
            }
        }

        stage('Tests') {
            steps {
                // Передаем выбранный файл конфигурации в тесты и при необходимости используем фиктивный секрет
                withCredentials([string(credentialsId: 'library-renewal-token', variable: 'RENEWAL_ACCESS_TOKEN')]) {
                    bat "mvn test -Dapp.config=${env.CONFIG_FILE}"
                }
            }
        }

        stage('Package') {
            steps {
                bat 'mvn package -DskipTests'
            }
        }

        stage('Verify Configuration & Run Demo') {
            steps {
                // Безопасная передача тестового секрета из Jenkins Credentials без вывода в консоль
                withCredentials([string(credentialsId: 'library-renewal-token', variable: 'RENEWAL_ACCESS_TOKEN')]) {
                    bat "mvn exec:java -Dexec.mainClass=org.example.Main -Dapp.config=${env.CONFIG_FILE} -Dapp.demo=true"
                }
            }
        }
    }
}
