export const ANDROID_APP_VERSION = 'v1.0.0';
export const ANDROID_MIN_OS = 'Android 7.0+ (API 24)';
export const ANDROID_APK_SIZE = '~25 MB';

export const ANDROID_RELEASE_URL = 'https://github.com/krnike96/ride-alert/releases/latest';

export const ANDROID_APK_URL: string =
  import.meta.env.VITE_ANDROID_APK_URL ||
  'https://github.com/krnike96/ride-alert/releases/latest/download/RideAlert-v1.0.0.apk';
