# -*- mode: Python -*-
# availability in the local kind cluster. Loaded by infra's Tiltfile:
#   cd ../../infra && make up PROFILE=all SERVICES=availability
# Paths below are relative to this file's folder.
load('../../infra/tilt/service_db.Tiltfile', 'service_db')

rest = service_db('availability', helm('chart', name='availability', namespace='shiftify-dev', values=['chart/values-dev.yaml']))
k8s_yaml(rest)

local_resource('availability-jar', 'bash ./gradlew bootJar',
               deps=['build.gradle.kts', 'settings.gradle.kts', 'gradle', 'gradlew', 'src/main'],
               labels=['availability'], allow_parallel=True)
docker_build('shiftify/availability', '.', only=['Dockerfile', 'build/libs/availability-0.1.0-SNAPSHOT.jar'])

k8s_resource('availability', labels=['availability'],
             resource_deps=['availability-jar', 'availability-db-ready', 'realm-shiftify-dev', 'gateway'],
             objects=['availability:httproute:shiftify-dev', 'availability-jwt:securitypolicy:shiftify-dev'])

k8s_resource(new_name='availability-topic', labels=['availability'], resource_deps=['kafka'],
             objects=['availability.availability.v1:kafkatopic:platform'])

local_resource('availability-event-schema', 'bash scripts/register-dev-schema.sh',
               deps=['scripts/register-dev-schema.sh', 'contracts/events/availability.changed.v1.schema.json'],
               labels=['availability'], resource_deps=['apicurio', 'kafka-connect'])
