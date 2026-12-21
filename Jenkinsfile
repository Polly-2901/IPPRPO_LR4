pipeline {
    agent any

    parameters {
        choice(name: 'ENVIRONMENT', choices: ['dev', 'test'], description: 'Target environment')
    }

    environment {

        DEPLOY_DIR = 'C:\\JenkinsDeploy\\MyApplication'
        JAR_NAME   = 'application.jar'
        MVN_CMD    = 'mvn'
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
            }
        }

        stage('Build') {
            steps {
                bat "${MVN_CMD} clean compile -DskipTests"
            }
        }

        stage('Static Analysis') {
            steps {
                bat "${MVN_CMD} checkstyle:check"
            }
        }

        stage('Test') {
            steps {
                bat "${MVN_CMD} test -Dtest=LibraryTest"
            }
        }

        stage('Reliability Testing') {
            steps {
                echo 'Running reliability, negative and boundary tests...'
                bat "${MVN_CMD} test -Dtest=LibraryReliabilityTest"
            }
        }

        stage('Package') {
            steps {
                bat "${MVN_CMD} package -DskipTests"
            }
        }

        stage('Deploy') {
            steps {
                bat """
                    if not exist "target\\${JAR_NAME}" (
                        echo [ERROR] Artifact target\\${JAR_NAME} not found!
                        exit /b 1
                    )
                    if not exist "config\\${params.ENVIRONMENT}.properties" (
                        echo [ERROR] Config config\\${params.ENVIRONMENT}.properties not found!
                        exit /b 1
                    )
                    if not exist "${DEPLOY_DIR}" mkdir "${DEPLOY_DIR}"
                    if not exist "${DEPLOY_DIR}\\config" mkdir "${DEPLOY_DIR}\\config"
                    if not exist "${DEPLOY_DIR}\\backup" mkdir "${DEPLOY_DIR}\\backup"

                    if exist "${DEPLOY_DIR}\\${JAR_NAME}" (
                        echo Backing up previous version...
                        copy /Y "${DEPLOY_DIR}\\${JAR_NAME}" "${DEPLOY_DIR}\\backup\\previous-${JAR_NAME}"
                    )

                    copy /Y "target\\${JAR_NAME}" "${DEPLOY_DIR}\\${JAR_NAME}"
                    copy /Y "config\\dev.properties" "${DEPLOY_DIR}\\config\\dev.properties"
                    copy /Y "config\\test.properties" "${DEPLOY_DIR}\\config\\test.properties"
                """
            }
        }

        stage('Run and Verify') {
            steps {
                bat """
                    echo Starting smoke verification for ${params.ENVIRONMENT}...
                    java -Dapp.config="${DEPLOY_DIR}\\config\\${params.ENVIRONMENT}.properties" -Dapp.demo=true -jar "${DEPLOY_DIR}\\${JAR_NAME}"
                    if errorlevel 1 (
                        echo [ERROR] Smoke verification failed! Rolling back to previous version...
                        if exist "${DEPLOY_DIR}\\backup\\previous-${JAR_NAME}" (
                            copy /Y "${DEPLOY_DIR}\\backup\\previous-${JAR_NAME}" "${DEPLOY_DIR}\\${JAR_NAME}"
                        )
                        exit /b 1
                    )
                """
            }
        }
    }

    post {
        success {
            echo 'Pipeline finished successfully.'
        }
        failure {
            echo 'Pipeline failed. Check Console Output for details.'
        }
    }
}
