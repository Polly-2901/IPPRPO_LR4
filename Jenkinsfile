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
                script {
                    bat '''
                        @echo off
                        if not exist "target\\%JAR_NAME%" (
                            echo [ERROR] Artifact target\\%JAR_NAME% was not found!
                            exit /b 1
                        )
                        if not exist "config\\dev.properties" (
                            echo [ERROR] Configuration config\\dev.properties was not found!
                            exit /b 1
                        )
                        if not exist "config\\test.properties" (
                            echo [ERROR] Configuration config\\test.properties was not found!
                            exit /b 1
                        )

                        if not exist "%DEPLOY_DIR%" mkdir "%DEPLOY_DIR%"
                        if not exist "%DEPLOY_DIR%\\config" mkdir "%DEPLOY_DIR%\\config"
                        if not exist "%DEPLOY_DIR%\\backup" mkdir "%DEPLOY_DIR%\\backup"

                        if exist "%DEPLOY_DIR%\\%JAR_NAME%" (
                            echo [INFO] Backing up previous version of %JAR_NAME%...
                            copy /Y "%DEPLOY_DIR%\\%JAR_NAME%" "%DEPLOY_DIR%\\backup\\previous-%JAR_NAME%"
                            if errorlevel 1 (
                                echo [ERROR] Failed to create backup! Deployment aborted.
                                exit /b 1
                            )
                        ) else (
                            echo [INFO] No previous version found in %DEPLOY_DIR% (initial deployment).
                        )

                        echo [INFO] Copying new %JAR_NAME% and configuration files to %DEPLOY_DIR%...
                        copy /Y "target\\%JAR_NAME%" "%DEPLOY_DIR%\\%JAR_NAME%"
                        if errorlevel 1 (
                            echo [ERROR] Failed to copy JAR to %DEPLOY_DIR%!
                            exit /b 1
                        )

                        copy /Y "config\\dev.properties" "%DEPLOY_DIR%\\config\\dev.properties"
                        if errorlevel 1 exit /b 1

                        copy /Y "config\\test.properties" "%DEPLOY_DIR%\\config\\test.properties"
                        if errorlevel 1 exit /b 1

                        if not exist "%DEPLOY_DIR%\\%JAR_NAME%" exit /b 1
                        if not exist "%DEPLOY_DIR%\\config\\dev.properties" exit /b 1
                        if not exist "%DEPLOY_DIR%\\config\\test.properties" exit /b 1

                        echo [SUCCESS] Deployment files copied and verified in %DEPLOY_DIR%.
                    '''
                }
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
                                set DEPLOYED_CONFIG=%DEPLOY_DIR%\\config\\${params.ENVIRONMENT}.properties
                                if not exist "%DEPLOYED_CONFIG%" (
                                    echo [ERROR] Deployed config %DEPLOYED_CONFIG% not found!
                                    exit /b 1
                                )
                                echo [INFO] Running deployed application in environment: ${params.ENVIRONMENT}
                                java -Dapp.config="%DEPLOYED_CONFIG%" -Dapp.demo=true -jar "%DEPLOY_DIR%\\%JAR_NAME%"
                            """
                        )
                    }

                    if (status != 0) {
                        echo "[ERROR] Application run/verification failed with exit code ${status}. Starting rollback..."
                        def rollbackStatus = bat(
                            returnStatus: true,
                            script: '''
                                @echo off
                                if exist "%DEPLOY_DIR%\\backup\\previous-%JAR_NAME%" (
                                    copy /Y "%DEPLOY_DIR%\\backup\\previous-%JAR_NAME%" "%DEPLOY_DIR%\\%JAR_NAME%"
                                    if errorlevel 1 (
                                        echo [ROLLBACK-ERROR] Failed to restore previous JAR!
                                        exit /b 1
                                    )
                                    echo [ROLLBACK] Previous version of %JAR_NAME% has been restored.
                                ) else (
                                    echo [ROLLBACK-ERROR] Rollback impossible: backup\\previous-%JAR_NAME% does not exist!
                                    exit /b 1
                                )
                            '''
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
