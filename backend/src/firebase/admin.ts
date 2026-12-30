import { getApp, getApps, initializeApp, type App, type AppOptions } from 'firebase-admin/app';
import { getAuth, type Auth } from 'firebase-admin/auth';
import { getFirestore, type Firestore } from 'firebase-admin/firestore';
import { getStorage, type Storage } from 'firebase-admin/storage';

export interface FirebaseServices {
  app: App;
  auth: Auth;
  db: Firestore;
  storage: Storage;
}

/**
 * Initializes Firebase Admin SDK idempotently using Application Default Credentials.
 */
export function initFirebaseServices(options: {
  projectId?: string | undefined;
  storageBucket?: string | undefined;
} = {}): FirebaseServices {
  const appOptions: AppOptions = {};
  if (options.projectId) {
    appOptions.projectId = options.projectId;
  }
  if (options.storageBucket) {
    appOptions.storageBucket = options.storageBucket;
  }

  const app = getApps().length > 0 ? getApp() : initializeApp(appOptions);
  return {
    app,
    auth: getAuth(app),
    db: getFirestore(app),
    storage: getStorage(app)
  };
}
