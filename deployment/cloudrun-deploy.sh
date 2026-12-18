#!/usr/bin/env bash
set -euo pipefail

# Deploy FAIZ AI 24/7 Webhook Backend to Google Cloud Run
# Usage: PROJECT_ID=your-gcp-project REGION=europe-west2 ./deployment/cloudrun-deploy.sh

PROJECT_ID="${PROJECT_ID:?Please set PROJECT_ID}"
REGION="${REGION:-europe-west2}"
SERVICE_NAME="${SERVICE_NAME:-faiz-ai-backend}"

gcloud run deploy "$SERVICE_NAME" \
  --source ./backend \
  --project "$PROJECT_ID" \
  --region "$REGION" \
  --platform managed \
  --allow-unauthenticated \
  --min-instances 1 \
  --set-env-vars "FIRESTORE_DATABASE_ID=ai-studio-android-faizai-b1772bfa-fea2-43b1-ba7b-29199e1b925a"
