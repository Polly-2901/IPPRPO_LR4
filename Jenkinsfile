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
        DEPLOY_DIR = 'C:\\JenkinsDeploy\\MyApplication'
        JAR_NAME = 'application.jar'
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
                    def deployScript = """@echo off
        set "DEPLOY_DIR=${env.DEPLOY_DIR}"
        set "JAR_NAME=${env.JAR_NAME}"

        if not exist "target\\%JAR_NAME%" exit /b 1
        if not exist "config\\dev.properties" exit /b 1
        if not exist "config\\test.properties" exit /b 1

        if not exist "%DEPLOY_DIR%" mkdir "%DEPLOY_DIR%"
        if not exist "%DEPLOY_DIR%\\config" mkdir "%DEPLOY_DIR%\\config"
        if not exist "%DEPLOY_DIR%\\backup" mkdir "%DEPLOY_DIR%\\backup"

        if exist "%DEPLOY_DIR%\\%JAR_NAME%" (
            echo [INFO] Backing up previous version...
            copy /Y "%DEPLOY_DIR%\\%JAR_NAME%" "%DEPLOY_DIR%\\backup\\previous-%JAR_NAME%" >nul
            if errorlevel 1 exit /b 1
        )

        echo [INFO] Copying new %JAR_NAME% and configs...
        copy /Y "target\\%JAR_NAME%" "%DEPLOY_DIR%\\%JAR_NAME%" >nul
        if errorlevel 1 exit /b 1
        copy /Y "config\\dev.properties" "%DEPLOY_DIR%\\config\\dev.properties" >nul
        if errorlevel 1 exit /b 1
        copy /Y "config\\test.properties" "%DEPLOY_DIR%\\config\\test.properties" >nul
        if errorlevel 1 exit /b 1

        exit /b 0
        """
                    writeFile file: 'lr8_deploy.bat', text: deployScript
                    bat 'lr8_deploy.bat'
                }
            }
        }

        stage('Verify Configuration & Run Demo') {
            steps {
                script {
                    def verifyScript = """@echo off
        set "DEPLOY_DIR=${env.DEPLOY_DIR}"
        set "JAR_NAME=${env.JAR_NAME}"
        set "CFG=%DEPLOY_DIR%\\config\\${params.APP_ENV}.properties"

        if not exist "%CFG%" exit /b 1
        java -Dapp.config="%CFG%" -Dapp.demo=true -jar "%DEPLOY_DIR%\\%JAR_NAME%"
        exit /b %ERRORLEVEL%
        """
                    writeFile file: 'lr8_verify.bat', text: verifyScript

                    def status = 1
                    withCredentials([string(credentialsId: 'library-renewal-token', variable: 'RENEWAL_ACCESS_TOKEN')]) {
                        status = bat(returnStatus: true, script: 'lr8_verify.bat')
                    }

                    if (status != 0) {
                        echo "[ERROR] Verification failed with exit code ${status}. Starting rollback..."
                        def rollbackScript = """@echo off
        set "DEPLOY_DIR=${env.DEPLOY_DIR}"
        set "JAR_NAME=${env.JAR_NAME}"

        if not exist "%DEPLOY_DIR%\\backup\\previous-%JAR_NAME%" (
            echo [ROLLBACK-ERROR] Backup not found
            exit /b 1
        )

        copy /Y "%DEPLOY_DIR%\\backup\\previous-%JAR_NAME%" "%DEPLOY_DIR%\\%JAR_NAME%" >nul
        if errorlevel 1 (
            echo [ROLLBACK-ERROR] Failed to restore %JAR_NAME%
            exit /b 1
        )

        echo [ROLLBACK] Restored previous %JAR_NAME% from backup.
        exit /b 0
        """
                        writeFile file: 'lr8_rollback.bat', text: rollbackScript
                        bat 'lr8_rollback.bat'
                        error("Pipeline failed during verification (exit code: ${status}); rollback executed.")
                    }
                }
            }
        }
    }
}
