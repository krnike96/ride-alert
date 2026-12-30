import { ShieldCheck, Smartphone } from 'lucide-react';
import { AppDownloadActions, AppDownloadQr, AppMetaSummary } from '../../components/AppDownloadQr';
import { PageHeader, StatusBadge } from '../../components/ui';
import { ANDROID_APK_URL } from '../../lib/appDownload';

export default function GetAppPage() {
  return (
    <>
      <PageHeader
        title="Get the Android app"
        subtitle="Install the RideAlert driver app directly on an Android phone or share the link."
      />

      <section
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(300px, 1fr))',
          gap: '20px',
          alignItems: 'stretch',
        }}
      >
        <div
          className="ra-card"
          style={{
            display: 'flex',
            flexDirection: 'column',
            justifyContent: 'space-between',
            gap: '20px',
          }}
        >
          <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
              <span
                style={{
                  width: '40px',
                  height: '40px',
                  borderRadius: '12px',
                  background: 'var(--color-brand-soft)',
                  color: 'var(--color-brand-text)',
                  display: 'inline-flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                }}
              >
                <Smartphone size={20} aria-hidden="true" />
              </span>
              <div>
                <h2 className="ra-card-title" style={{ margin: 0 }}>
                  RideAlert for Android
                </h2>
                <AppMetaSummary />
              </div>
              <StatusBadge tone="info" className="ml-auto">
                Direct APK
              </StatusBadge>
            </div>

            <p style={{ margin: 0, fontSize: '14px', lineHeight: 1.6, color: 'var(--text-secondary)' }}>
              On-device eye-closure and motion fatigue detection built with Kotlin, Jetpack Compose, CameraX, and ML Kit. Works offline and syncs trips and alerts automatically when connected.
            </p>

            <div
              style={{
                padding: '10px 12px',
                borderRadius: 'var(--radius-control)',
                background: 'var(--bg-surface-subtle)',
                border: '1px solid var(--border-default)',
                fontSize: '12px',
                color: 'var(--text-secondary)',
                wordBreak: 'break-all',
              }}
              className="mono"
            >
              {ANDROID_APK_URL}
            </div>
          </div>

          <div style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
            <AppDownloadActions />
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px', fontSize: '12.5px', color: 'var(--text-muted)' }}>
              <ShieldCheck size={15} aria-hidden="true" style={{ flexShrink: 0 }} />
              <span>Camera frames are processed in memory on-device only. No video is recorded or uploaded.</span>
            </div>
          </div>
        </div>

        <div
          className="ra-card"
          style={{
            display: 'flex',
            flexDirection: 'column',
            alignItems: 'center',
            justifyContent: 'center',
            textAlign: 'center',
            gap: '14px',
          }}
        >
          <AppDownloadQr size={190} />
          <div>
            <h2 className="ra-card-title" style={{ margin: '0 0 4px 0' }}>
              Scan with your phone
            </h2>
            <p style={{ margin: 0, fontSize: '13px', color: 'var(--text-secondary)', maxWidth: '280px' }}>
              Point your Android camera at this QR code to download the APK directly to your device.
            </p>
          </div>
        </div>
      </section>

      <div className="ra-card">
        <h2 className="ra-card-title" style={{ marginBottom: '12px' }}>
          How to install and try it
        </h2>
        <ol
          style={{
            margin: 0,
            paddingLeft: '20px',
            display: 'flex',
            flexDirection: 'column',
            gap: '8px',
            fontSize: '13.5px',
            color: 'var(--text-secondary)',
            lineHeight: 1.6,
          }}
        >
          <li>Download the APK on an Android phone (tap the button above or scan the QR code).</li>
          <li>Open the downloaded file and allow installs from your browser or files app when prompted.</li>
          <li>Create a driver under <strong>Drivers</strong> (and optionally assign a vehicle under <strong>Vehicles</strong>) in this dashboard.</li>
          <li>Sign in on the Android app using the driver employee code and PIN to start monitoring and see live alerts appear here.</li>
        </ol>
      </div>
    </>
  );
}
