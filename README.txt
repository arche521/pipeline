Deploy Quick Guide

1) Files to deliver
- pipeline-images-1.0.0.tar
- .env
- docker-compose.prod.yml
- README.txt
- webserver/ (source)
- inference/ (source)

2) Prerequisites
- Docker, Docker Compose
- .env file present in project root
- Image archive file: pipeline-images-1.0.0.tar

3) Start (production compose)
- docker load -i pipeline-images-1.0.0.tar
- docker compose -f docker-compose.prod.yml up -d

4) Stop
- docker compose -f docker-compose.prod.yml down

5) Check status
- docker compose -f docker-compose.prod.yml ps
- docker compose -f docker-compose.prod.yml logs -f

6) Important
- Service images in .env must match built/pushed tags.
- Current expected tags are:
  myrepo/pipeline-pose-service:1.0.0
  myrepo/pipeline-speech-service:1.0.0
  myrepo/pipeline-pose-speech-join-service:1.0.0
  myrepo/pipeline-backup-service:1.0.0
  myrepo/mock-oxr-auth:1.0.0
