import { useState } from 'react';
import { QRCodeSVG } from 'qrcode.react';
import { Check, Copy, Download, ExternalLink, Share2 } from 'lucide-react';
import { toast } from 'sonner';
import {
  ANDROID_APK_SIZE,
  ANDROID_APK_URL,
  ANDROID_APP_VERSION,
  ANDROID_MIN_OS,
  ANDROID_RELEASE_URL,
} from '../lib/appDownload';

export function AppDownloadQr({ size = 180 }: { size?: number }) {
  return (
    <div
      style={{
        display: 'inline-flex',
        padding: '14px',
        background: '#FFFFFF',
        borderRadius: '14px',
        border: '1px solid var(--border-default)',
        boxShadow: 'var(--shadow-sm)',
      }}
    >
      <QRCodeSVG
        value={ANDROID_APK_URL}
        size={size}
        level="M"
        fgColor="#0F172A"
        bgColor="#FFFFFF"
        title="Scan to download RideAlert Android APK"
      />
    </div>
  );
}

export function AppDownloadActions({ compact = false }: { compact?: boolean }) {
  const [copied, setCopied] = useState(false);

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(ANDROID_APK_URL);
      setCopied(true);
      toast.success('Download link copied to clipboard.');
      window.setTimeout(() => setCopied(false), 2000);
    } catch {
      toast.error('Could not copy link. Copy it manually from the release page.');
    }
  };

  const handleShare = async () => {
    if (typeof navigator.share !== 'function') {
      await handleCopy();
      return;
    }
    try {
      await navigator.share({
        title: `RideAlert for Android (${ANDROID_APP_VERSION})`,
        text: 'Download the RideAlert driver fatigue monitoring Android app.',
        url: ANDROID_APK_URL,
      });
    } catch (err) {
      if ((err as { name?: string })?.name !== 'AbortError') {
        await handleCopy();
      }
    }
  };

  return (
    <div style={{ display: 'flex', flexWrap: 'wrap', gap: '8px', alignItems: 'center' }}>
      <a
        href={ANDROID_APK_URL}
        download
        rel="noopener noreferrer"
        className={`ra-btn ra-btn-primary${compact ? ' ra-btn-sm' : ''}`}
      >
        <Download size={compact ? 14 : 16} aria-hidden="true" />
        <span>Download APK ({ANDROID_APP_VERSION})</span>
      </a>
      <button
        type="button"
        className={`ra-btn${compact ? ' ra-btn-sm' : ''}`}
        onClick={() => void handleCopy()}
      >
        {copied ? <Check size={compact ? 14 : 15} aria-hidden="true" /> : <Copy size={compact ? 14 : 15} aria-hidden="true" />}
        <span>{copied ? 'Copied' : 'Copy link'}</span>
      </button>
      {!compact && (
        <button
          type="button"
          className="ra-btn"
          onClick={() => void handleShare()}
        >
          <Share2 size={15} aria-hidden="true" />
          <span>Share</span>
        </button>
      )}
      <a
        href={ANDROID_RELEASE_URL}
        target="_blank"
        rel="noopener noreferrer"
        className={`ra-btn ra-btn-ghost${compact ? ' ra-btn-sm' : ''}`}
      >
        <ExternalLink size={compact ? 13 : 14} aria-hidden="true" />
        <span>Release notes</span>
      </a>
    </div>
  );
}

export function AppMetaSummary() {
  return (
    <span className="mono" style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
      {ANDROID_APP_VERSION} | {ANDROID_MIN_OS} | {ANDROID_APK_SIZE}
    </span>
  );
}
