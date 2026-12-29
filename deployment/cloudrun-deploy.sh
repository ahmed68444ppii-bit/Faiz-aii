#!/usr/bin/env bash
set -euo pipefail

# Deploy FAIZ AI 24/7 WhatsApp Linked Devices & Webhook Backend to Google Cloud Run
# Usage: ./deployment/cloudrun-deploy.sh  (no GEMINI_API_KEY required — uses Cloud Run Vertex AI)

PROJECT_ID="${PROJECT_ID:-gen-lang-client-0085737492}"
REGION="${REGION:-europe-west2}"
VERTEX_LOCATION="${VERTEX_LOCATION:-us-central1}"
SERVICE_NAME="${SERVICE_NAME:-faiz-ai-backend}"
DB_ID="${FIRESTORE_DATABASE_ID:-ai-studio-android-faizai-b1772bfa-fea2-43b1-ba7b-29199e1b925a}"

echo "Enabling required Google Cloud APIs for ${PROJECT_ID}..."
gcloud services enable \
  run.googleapis.com \
  cloudbuild.googleapis.com \
  artifactregistry.googleapis.com \
  aiplatform.googleapis.com \
  firestore.googleapis.com \
  --project "$PROJECT_ID"

PROJECT_NUMBER="$(gcloud projects describe "$PROJECT_ID" --format='value(projectNumber)')"
COMPUTE_SA="${PROJECT_NUMBER}-compute@developer.gserviceaccount.com"
gcloud projects add-iam-policy-binding "$PROJECT_ID" \
  --member="serviceAccount:${COMPUTE_SA}" \
  --role="roles/aiplatform.user" \
  --quiet >/dev/null || true
gcloud projects add-iam-policy-binding "$PROJECT_ID" \
  --member="serviceAccount:${COMPUTE_SA}" \
  --role="roles/datastore.user" \
  --quiet >/dev/null || true

ENV_VARS="FIRESTORE_DATABASE_ID=${DB_ID},GOOGLE_CLOUD_PROJECT=${PROJECT_ID},VERTEX_LOCATION=${VERTEX_LOCATION}"
if [[ -n "${GEMINI_API_KEY:-}" ]]; then
  ENV_VARS="${ENV_VARS},GEMINI_API_KEY=${GEMINI_API_KEY}"
fi

gcloud run deploy "$SERVICE_NAME" \
  --source ./backend \
  --project "$PROJECT_ID" \
  --region "$REGION" \
  --platform managed \
  --allow-unauthenticated \
  --min-instances 1 \
  --set-env-vars "$ENV_VARS"
