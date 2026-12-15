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
<<<<<<< HEAD
                script {
                    def deployScript = """@echo off
set "DEPLOY_DIR=${env.DEPLOY_DIR}"
set "JAR_NAME=${env.JAR_NAME}"

if not exist "target\\%JAR_NAME%" goto err_jar
if not exist "config\\dev.properties" goto err_dev
if not exist "config\\test.properties" goto err_test

if not exist "%DEPLOY_DIR%" mkdir "%DEPLOY_DIR%"
if not exist "%DEPLOY_DIR%\\config" mkdir "%DEPLOY_DIR%\\config"
if not exist "%DEPLOY_DIR%\\backup" mkdir "%DEPLOY_DIR%\\backup"

if exist "%DEPLOY_DIR%\\%JAR_NAME%" (
    echo [INFO] Backing up previous version...
    copy /Y "%DEPLOY_DIR%\\%JAR_NAME%" "%DEPLOY_DIR%\\backup\\previous-%JAR_NAME%" >nul
    if errorlevel 1 goto err_backup
) else (
    echo [INFO] Initial deployment: no previous JAR found.
)

echo [INFO] Copying new JAR and configs...
copy /Y "target\\%JAR_NAME%" "%DEPLOY_DIR%\\%JAR_NAME%" >nul
if errorlevel 1 goto err_copy

copy /Y "config\\dev.properties" "%DEPLOY_DIR%\\config\\dev.properties" >nul
if errorlevel 1 goto err_copy

copy /Y "config\\test.properties" "%DEPLOY_DIR%\\config\\test.properties" >nul
if errorlevel 1 goto err_copy

if not exist "%DEPLOY_DIR%\\%JAR_NAME%" goto err_copy
if not exist "%DEPLOY_DIR%\\config\\dev.properties" goto err_copy
if not exist "%DEPLOY_DIR%\\config\\test.properties" goto err_copy

echo [SUCCESS] Deployed to %DEPLOY_DIR%.
exit /b 0

:err_jar
echo [ERROR] Missing target\\%JAR_NAME%
exit /b 1

:err_dev
echo [ERROR] Missing config\\dev.properties
exit /b 1

:err_test
echo [ERROR] Missing config\\test.properties
exit /b 1

:err_backup
echo [ERROR] Backup failed
exit /b 1

:err_copy
echo [ERROR] Copy failed
exit /b 1
"""
                    writeFile file: 'lr8_deploy.bat', text: deployScript
                    bat 'lr8_deploy.bat'
                }
            }
        }

        stage('Run and Verify') {
            steps {
                script {
                    def verifyScript = """@echo off
set "DEPLOY_DIR=${env.DEPLOY_DIR}"
set "JAR_NAME=${env.JAR_NAME}"
set "CFG=%DEPLOY_DIR%\\config\\${params.ENVIRONMENT}.properties"

if not exist "%CFG%" (
    echo [ERROR] Missing config %CFG%
    exit /b 1
)

echo [INFO] Running %JAR_NAME% with env=${params.ENVIRONMENT}
java -Dapp.config="%CFG%" -Dapp.demo=true -jar "%DEPLOY_DIR%\\%JAR_NAME%"
exit /b %ERRORLEVEL%
"""
                    writeFile file: 'lr8_verify.bat', text: verifyScript

                    def status = 1
                    withCredentials([string(credentialsId: 'library-renewal-token', variable: 'RENEWAL_ACCESS_TOKEN')]) {
                        status = bat(returnStatus: true, script: 'lr8_verify.bat')
                    }

                    if (status != 0) {
                        echo "[ERROR] Run and Verify failed with code ${status}. Rolling back..."
                        def rollbackScript = """@echo off
set "DEPLOY_DIR=${env.DEPLOY_DIR}"
set "JAR_NAME=${env.JAR_NAME}"

if not exist "%DEPLOY_DIR%\\backup\\previous-%JAR_NAME%" (
    echo [ROLLBACK-ERROR] No backup found
    exit /b 1
)

copy /Y "%DEPLOY_DIR%\\backup\\previous-%JAR_NAME%" "%DEPLOY_DIR%\\%JAR_NAME%" >nul
if errorlevel 1 (
    echo [ROLLBACK-ERROR] Restore failed
    exit /b 1
)

echo [ROLLBACK] Restored previous %JAR_NAME%
exit /b 0
"""
                        writeFile file: 'lr8_rollback.bat', text: rollbackScript
                        bat 'lr8_rollback.bat'
                        error("Deployment failed at Run and Verify (exit code: ${status}).")
                    } else {
                        echo "[SUCCESS] Run and Verify passed for ${params.ENVIRONMENT}."
                    }
=======
                withCredentials([string(credentialsId: 'library-renewal-token', variable: 'RENEWAL_ACCESS_TOKEN')]) {
                    bat "%MVN_CMD% exec:java -Dexec.mainClass=org.example.Main -Dapp.config=${env.CONFIG_FILE} -Dapp.demo=true"
>>>>>>> d260ac9 (Fixted Ep4)
                }
            }
        }
    }
}