# hmpps-person-record
[![Ministry of Justice Repository Compliance Badge](https://github-community.service.justice.gov.uk/repository-standards/api/hmpps-person-record/badge?style=flat)](https://github-community.service.justice.gov.uk/repository-standards/hmpps-person-record)

[![API docs](https://img.shields.io/badge/API_docs_-view-85EA2D.svg?logo=swagger)](https://hmpps-person-record-dev.hmpps.service.justice.gov.uk/swagger-ui.html)

HMPPS Person Record is a service for managing identity data about the people we look after in HMPPS. 
Dealing with record updates and creation, as well detecting/preventing any duplicate person records that have been created.

## Service
For any service enquiries / troubleshooting see the [runbook](./runbooks/000-Person-Record.md).

## Domain events

The [AsyncAPI document](./async-api.yml) describes the probation person and address created,
updated and deleted events published by this service. Note, it does not yet list all
published events.

## Development

### Prerequisites
- JDK 25

### Running tests
```
$ make test

$ make e2e-test
```

### Deployment

All Pact provider verification runs must supply `providerAppVersion` matching the
code being verified; there is no fallback to the broker's latest version.
Webhooks must supply `providerTag` as comma-separated tags containing exactly one
distinct full 40-character commit SHA. JSON arrays are not supported.
Manual runs accept a single Git reference in `providerTag`, falling back to the
workflow commit when omitted. The resolved reference is also published as the
provider tag.

After each successful deployment to dev, preprod or prod, the pipeline records the
same application version for both `hmpps-person-record` and
`hmpps-person-record-events` in the Pact Broker. Events deployment recording must
succeed before promotion to the next environment.
 
Helm is used to deploy the service to a Kubernetes Cluster using templates in the [`helm_deploy` folder](./helm_deploy).

### Running Service Locally

Mostly runs against dev services, uses localstack for the queues

`$ make run-local`

## Run all applications locally in Docker

`docker compose -f docker-compose-all-apps.yml up`

You can log into the front end via http://localhost:9090

Credentials can be found [here](https://dsdmoj.atlassian.net/wiki/spaces/PRD/pages/6135579800/Running+Person+Record+Locally)

### process a Common Platform message when running locally

get the court case topic arn:

`AWS_REGION=eu-west-2 AWS_ACCESS_KEY_ID=key AWS_SECRET_ACCESS_KEY=secret aws --endpoint-url=http://localhost:4566 sns list-topics`

```shell
AWS_REGION=eu-west-2 AWS_ACCESS_KEY_ID=key AWS_SECRET_ACCESS_KEY=secret aws --endpoint-url=http://localhost:4566 sns publish \
    --topic-arn TOPIC_ARN_HERE \
    --message-attributes file://$(pwd)/src/test/resources/examples/commonPlatformMessageAttributes.json \
    --message file://$(pwd)/src/test/resources/examples/commonPlatformMessage.json \
    --message-group-id 123 
```

### Working with AWS resources

You can retrieve the queue URLs from the secrets like this (preprod court cases queue URL):
`cloud-platform decode-secret -n hmpps-person-record-preprod -s sqs-cpr-court-cases-secret | jq -r '.data.sqs_queue_url'`

We can access queues, topics and all other AWS dependencies using the [service pod provided by cloud-platform](https://user-guide.cloud-platform.service.justice.gov.uk/documentation/other-topics/cloud-platform-service-pod.html). 
There is currently an instance running in preprod and prod - see the link above for instructions on how to get a shell on it.

Then you can run AWS CLI commands on the pod like this:

`aws sqs get-queue-attributes --queue-url <COURT_CASES_QUEUE_URL> --attribute-names ApproximateNumberOfMessages`


#### Localstack command to create FIFO topic

`AWS_REGION=eu-west-2 AWS_ACCESS_KEY_ID=key AWS_SECRET_ACCESS_KEY=secret aws --endpoint-url=http://localhost:4566 sns create-topic --name courteventstopic.fifo --attributes '{"FifoTopic": "true", "ContentBasedDeduplication": "true"}'`

`AWS_REGION=eu-west-2 AWS_ACCESS_KEY_ID=key AWS_SECRET_ACCESS_KEY=secret aws --endpoint-url=http://localhost:4566 sqs create-queue --queue-name cpr_court_events_queue.fifo --attributes '{"FifoQueue": "true", "ContentBasedDeduplication": "true"}'`

`AWS_REGION=eu-west-2 AWS_ACCESS_KEY_ID=key AWS_SECRET_ACCESS_KEY=secret aws --endpoint-url=http://localhost:4566 sns subscribe --topic-arn arn:aws:sns:eu-west-2:000000000000:courteventstopic.fifo --protocol sqs --notification-endpoint arn:aws:sqs:eu-west-2:000000000000:cpr_court_events_queue.fifo`
