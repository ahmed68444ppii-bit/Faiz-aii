/**
 * Firestore-backed Baileys multi-tenant auth state adapter.
 * Keeps WhatsApp Linked Device encryption keys safely under
 * users/{userId}/linkedDeviceAuth/* so Cloud Run restarts preserve sessions.
 */

function toSafeDocId(type, id) {
  const encoded = Buffer.from(`${type}:${id}`, "utf8").toString("base64url");
  return `k_${encoded}`.slice(0, 128);
}

async function clearFirestoreAuthState(db, userId) {
  const colRef = db.collection("users").doc(userId).collection("linkedDeviceAuth");
  const snap = await colRef.get();
  if (snap.empty) return;
  const chunks = [];
  for (let i = 0; i < snap.docs.length; i += 400) {
    chunks.push(snap.docs.slice(i, i + 400));
  }
  for (const chunk of chunks) {
    const batch = db.batch();
    for (const doc of chunk) {
      batch.delete(doc.ref);
    }
    await batch.commit();
  }
}

async function useFirestoreAuthState(db, userId, baileys) {
  const { BufferJSON, initAuthCreds, proto } = baileys;
  const colRef = db.collection("users").doc(userId).collection("linkedDeviceAuth");
  const credsRef = colRef.doc("creds");

  const readJson = async (ref) => {
    const snap = await ref.get();
    if (!snap.exists) return null;
    const raw = snap.data()?.json;
    if (typeof raw !== "string" || !raw) return null;
    return JSON.parse(raw, BufferJSON.reviver);
  };

  const writeJson = async (ref, value) => {
    const raw = JSON.stringify(value, BufferJSON.replacer);
    await ref.set({ json: raw, updatedAt: Date.now() });
  };

  let creds = await readJson(credsRef);
  if (!creds) {
    creds = initAuthCreds();
    await writeJson(credsRef, creds);
  }

  return {
    state: {
      creds,
      keys: {
        get: async (type, ids) => {
          const data = {};
          const docs = await Promise.all(
            ids.map(async (id) => {
              const ref = colRef.doc(toSafeDocId(type, id));
              let value = await readJson(ref);
              if (type === "app-state-sync-key" && value && proto?.Message?.AppStateSyncKeyData) {
                value = proto.Message.AppStateSyncKeyData.fromObject(value);
              }
              return [id, value];
            })
          );
          for (const [id, value] of docs) {
            if (value !== null && value !== undefined) {
              data[id] = value;
            }
          }
          return data;
        },
        set: async (data) => {
          let batch = db.batch();
          let ops = 0;
          for (const category of Object.keys(data)) {
            const categoryMap = data[category] || {};
            for (const id of Object.keys(categoryMap)) {
              const value = categoryMap[id];
              const ref = colRef.doc(toSafeDocId(category, id));
              if (value !== null && value !== undefined) {
                batch.set(ref, {
                  json: JSON.stringify(value, BufferJSON.replacer),
                  updatedAt: Date.now(),
                });
              } else {
                batch.delete(ref);
              }
              ops++;
              if (ops >= 400) {
                await batch.commit();
                batch = db.batch();
                ops = 0;
              }
            }
          }
          if (ops > 0) {
            await batch.commit();
          }
        },
      },
    },
    saveCreds: async () => {
      await writeJson(credsRef, creds);
    },
  };
}

module.exports = {
  useFirestoreAuthState,
  clearFirestoreAuthState,
};
