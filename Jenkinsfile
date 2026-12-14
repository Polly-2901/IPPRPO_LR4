pipeline {
    agent any

    parameters {
        choice(
            name: 'ENVIRONMENT',
            choices: ['dev', 'test'],
            description: 'Select environment for deployment and verification (dev or test)'
        )
    }

    environment {
        DEPLOY_DIR = 'C:\\JenkinsDeploy\\MyApplication'
        JAR_NAME = 'application.jar'
        CONFIG_FILE = "config/${params.ENVIRONMENT}.properties"
        MVN_CMD = '"C:\\Program Files\\Intellij IDEA\\plugins\\maven\\lib\\maven3\\bin\\mvn.cmd"'
    }

    stages {
        stage('Validate Environment Parameter') {
            steps {
                script {
                    if (!(params.ENVIRONMENT in ['dev', 'test'])) {
                        error("Unsupported environment: ${params.ENVIRONMENT}. Only dev or test are allowed.")
                    }
                    echo "Selected environment: ${params.ENVIRONMENT}, source configuration: ${env.CONFIG_FILE}"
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

        stage('Test') {
            steps {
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

        stage('Deploy') {
            steps {
                bat """
                    @echo off
                    if not exist "target\\${env.JAR_NAME}" goto missing_jar
                    if not exist "config\\dev.properties" goto missing_dev_cfg
                    if not exist "config\\test.properties" goto missing_test_cfg

                    if not exist "${env.DEPLOY_DIR}" mkdir "${env.DEPLOY_DIR}"
                    if not exist "${env.DEPLOY_DIR}\\config" mkdir "${env.DEPLOY_DIR}\\config"
                    if not exist "${env.DEPLOY_DIR}\\backup" mkdir "${env.DEPLOY_DIR}\\backup"

                    if exist "${env.DEPLOY_DIR}\\${env.JAR_NAME}" (
                        echo [INFO] Backing up previous version of ${env.JAR_NAME}...
                        copy /Y "${env.DEPLOY_DIR}\\${env.JAR_NAME}" "${env.DEPLOY_DIR}\\backup\\previous-${env.JAR_NAME}"
                        if errorlevel 1 goto backup_failed
                    ) else (
                        echo [INFO] No previous version found in ${env.DEPLOY_DIR} (initial deployment).
                    )

                    echo [INFO] Copying new ${env.JAR_NAME} and configuration files to ${env.DEPLOY_DIR}...
                    copy /Y "target\\${env.JAR_NAME}" "${env.DEPLOY_DIR}\\${env.JAR_NAME}"
                    if errorlevel 1 goto copy_failed

                    copy /Y "config\\dev.properties" "${env.DEPLOY_DIR}\\config\\dev.properties"
                    if errorlevel 1 goto copy_failed

                    copy /Y "config\\test.properties" "${env.DEPLOY_DIR}\\config\\test.properties"
                    if errorlevel 1 goto copy_failed

                    if not exist "${env.DEPLOY_DIR}\\${env.JAR_NAME}" goto copy_failed
                    if not exist "${env.DEPLOY_DIR}\\config\\dev.properties" goto copy_failed
                    if not exist "${env.DEPLOY_DIR}\\config\\test.properties" goto copy_failed

                    echo [SUCCESS] Deployment files copied and verified in ${env.DEPLOY_DIR}.
                    exit /b 0

                    :missing_jar
                    echo [ERROR] Artifact target\\${env.JAR_NAME} was not found!
                    exit /b 1

                    :missing_dev_cfg
                    echo [ERROR] Configuration config\\dev.properties was not found!
                    exit /b 1

                    :missing_test_cfg
                    echo [ERROR] Configuration config\\test.properties was not found!
                    exit /b 1

                    :backup_failed
                    echo [ERROR] Failed to create backup! Deployment aborted.
                    exit /b 1

                    :copy_failed
                    echo [ERROR] Failed to copy deployment files to ${env.DEPLOY_DIR}!
                    exit /b 1
                """
            }
        }

        stage('Run and Verify') {
            steps {
                script {
                    def status = 1
                    withCredentials([string(credentialsId: 'library-renewal-token', variable: 'RENEWAL_ACCESS_TOKEN')]) {
                        status = bat(
                            returnStatus: true,
                            script: """
                                @echo off
                                set "DEPLOYED_CONFIG=${env.DEPLOY_DIR}\\config\\${params.ENVIRONMENT}.properties"
                                if not exist "%DEPLOYED_CONFIG%" goto missing_dep_cfg
                                echo [INFO] Running deployed application in environment: ${params.ENVIRONMENT}
                                java -Dapp.config="%DEPLOYED_CONFIG%" -Dapp.demo=true -jar "${env.DEPLOY_DIR}\\${env.JAR_NAME}"
                                exit /b %ERRORLEVEL%

                                :missing_dep_cfg
                                echo [ERROR] Deployed config %DEPLOYED_CONFIG% not found!
                                exit /b 1
                            """
                        )
                    }

                    if (status != 0) {
                        echo "[ERROR] Application run/verification failed with exit code ${status}. Starting rollback..."
                        def rollbackStatus = bat(
                            returnStatus: true,
                            script: """
                                @echo off
                                if not exist "${env.DEPLOY_DIR}\\backup\\previous-${env.JAR_NAME}" goto no_backup
                                copy /Y "${env.DEPLOY_DIR}\\backup\\previous-${env.JAR_NAME}" "${env.DEPLOY_DIR}\\${env.JAR_NAME}"
                                if errorlevel 1 goto rollback_err
                                echo [ROLLBACK] Previous version of ${env.JAR_NAME} has been restored.
                                exit /b 0

                                :no_backup
                                echo [ROLLBACK-ERROR] Rollback impossible: backup\\previous-${env.JAR_NAME} does not exist!
                                exit /b 1

                                :rollback_err
                                echo [ROLLBACK-ERROR] Failed to restore previous JAR!
                                exit /b 1
                            """
                        )
                        error("Deployment failed at Run and Verify stage (exit code: ${status}).")
                    } else {
                        echo "[SUCCESS] Run and Verify passed for environment: ${params.ENVIRONMENT}."
                    }
                }
            }
        }
    }
}