pipeline {
    agent any

    options {
        skipDefaultCheckout(true)
        disableConcurrentBuilds()
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
                sh 'git log -1 --oneline'
            }
        }

        stage('Maven Package') {
            steps {
                sh '''
                    commit="$(git rev-parse HEAD)"
                    mvn -B clean package "-Drelease.commit=$commit" "-Drelease.build=$BUILD_NUMBER"
                '''
            }
        }

        stage('Smoke Test') {
            steps {
                sh 'bash scripts/smoke-test.sh target/release-signal.jar "$(git rev-parse HEAD)"'
                archiveArtifacts artifacts: 'target/release-signal.jar', fingerprint: true
            }
        }
    }
}	

