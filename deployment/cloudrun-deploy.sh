#!/usr/bin/env bash
set -euo pipefail

# Deploy FAIZ AI 24/7 WhatsApp Linked Devices & Webhook Backend to Google Cloud Run
# Works both on the Firebase project (gen-lang-client-0085737492) OR a user's own new GCP project.

FIREBASE_PROJECT_ID="${FIREBASE_PROJECT_ID:-gen-lang-client-0085737492}"
ACTIVE_GCLOUD_PROJECT="$(gcloud config get-value project 2>/dev/null || true)"
PROJECT_ID="${PROJECT_ID:-${ACTIVE_GCLOUD_PROJECT:-$FIREBASE_PROJECT_ID}}"
if [[ -z "$PROJECT_ID" || "$PROJECT_ID" == "(unset)" ]]; then
  PROJECT_ID="$FIREBASE_PROJECT_ID"
fi

REGION="${REGION:-europe-west2}"
VERTEX_LOCATION="${VERTEX_LOCATION:-us-central1}"
SERVICE_NAME="${SERVICE_NAME:-faiz-ai-backend}"
DB_ID="${FIRESTORE_DATABASE_ID:-ai-studio-android-faizai-b1772bfa-fea2-43b1-ba7b-29199e1b925a}"

echo "=================================================="
echo "FAIZ AI Cloud Run Deployment"
echo "Cloud Run Project : ${PROJECT_ID}"
echo "Firebase/Firestore: ${FIREBASE_PROJECT_ID}"
echo "Region            : ${REGION}"
echo "=================================================="

gcloud config set project "$PROJECT_ID" >/dev/null

echo "Enabling required Google Cloud APIs for ${PROJECT_ID}..."
gcloud services enable \
  run.googleapis.com \
  cloudbuild.googleapis.com \
  artifactregistry.googleapis.com \
  aiplatform.googleapis.com \
  --project "$PROJECT_ID"

if [[ "$PROJECT_ID" == "$FIREBASE_PROJECT_ID" ]]; then
  gcloud services enable firestore.googleapis.com --project "$PROJECT_ID" || true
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
fi

ENV_VARS="FIREBASE_PROJECT_ID=${FIREBASE_PROJECT_ID},FIRESTORE_DATABASE_ID=${DB_ID},GOOGLE_CLOUD_PROJECT=${PROJECT_ID},VERTEX_LOCATION=${VERTEX_LOCATION}"
if [[ -n "${GEMINI_API_KEY:-}" ]]; then
  ENV_VARS="${ENV_VARS},GEMINI_API_KEY=${GEMINI_API_KEY}"
fi
if [[ -n "${FIREBASE_SERVICE_ACCOUNT_BASE64:-}" ]]; then
  ENV_VARS="${ENV_VARS},FIREBASE_SERVICE_ACCOUNT_BASE64=${FIREBASE_SERVICE_ACCOUNT_BASE64}"
elif [[ -n "${FIREBASE_SERVICE_ACCOUNT_FILE:-}" && -f "${FIREBASE_SERVICE_ACCOUNT_FILE}" ]]; then
  SA_B64="$(base64 -w 0 "${FIREBASE_SERVICE_ACCOUNT_FILE}" 2>/dev/null || base64 "${FIREBASE_SERVICE_ACCOUNT_FILE}" | tr -d '\n')"
  ENV_VARS="${ENV_VARS},FIREBASE_SERVICE_ACCOUNT_BASE64=${SA_B64}"
fi

echo "Deploying ./backend to Cloud Run (${SERVICE_NAME})..."
gcloud run deploy "$SERVICE_NAME" \
  --source ./backend \
  --project "$PROJECT_ID" \
  --region "$REGION" \
  --platform managed \
  --allow-unauthenticated \
  --memory 1Gi \
  --cpu 1 \
  --min-instances 1 \
  --timeout 300 \
  --set-env-vars "$ENV_VARS"

SERVICE_URL="$(gcloud run services describe "$SERVICE_NAME" --project "$PROJECT_ID" --region "$REGION" --format='value(status.url)')"
echo ""
echo "=================================================="
echo "✅ DEPLOYMENT COMPLETE!"
echo "Backend URL (انسخ هذا الرابط وضعه في التطبيق):"
echo "${SERVICE_URL}"
echo "=================================================="
echo "Checking health endpoint..."
curl -fsS "${SERVICE_URL}/health" || true
echo ""
