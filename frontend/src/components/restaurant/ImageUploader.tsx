import { useRef, useState } from 'react';
import { ImagePlus, Loader2, Trash2 } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { uploadRestaurantImage } from '@/services/restaurant.service';
import { useUiStore } from '@/stores/ui.store';
import type { RestaurantImageType } from '@/types/restaurant';
import type { NormalizedApiError } from '@/lib/api-client';
import { env } from '@/config/env';

interface ImageUploaderProps {
  label: string;
  imageType: RestaurantImageType;
  value?: string | null;
  onChange: (imageUrl: string | null) => void;
  aspectClass?: string;
}

function resolvePreviewUrl(url: string): string {
  if (url.startsWith('http://') || url.startsWith('https://')) return url;
  return `${env.apiBaseUrl}${url}`;
}

export function ImageUploader({
  label,
  imageType,
  value,
  onChange,
  aspectClass = 'aspect-[16/10]',
}: ImageUploaderProps) {
  const inputRef = useRef<HTMLInputElement>(null);
  const [progress, setProgress] = useState<number>(0);
  const [isUploading, setIsUploading] = useState(false);
  const addToast = useUiStore((s) => s.addToast);

  const handleFileChange = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;

    if (file.size > 5 * 1024 * 1024) {
      addToast({
        variant: 'error',
        title: 'File too large',
        description: 'Please upload an image smaller than 5 MB.',
      });
      e.target.value = '';
      return;
    }

    setIsUploading(true);
    setProgress(10);
    try {
      const result = await uploadRestaurantImage(file, imageType, setProgress);
      onChange(result.imageUrl);
      addToast({
        variant: 'success',
        title: 'Image uploaded',
        description: `${label} saved successfully.`,
      });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({
        variant: 'error',
        title: 'Upload failed',
        description: apiErr.message || 'Only valid PNG, JPEG, WebP, or GIF images are allowed.',
      });
    } finally {
      setIsUploading(false);
      setProgress(0);
      e.target.value = '';
    }
  };

  return (
    <div className="space-y-2">
      <p className="text-sm font-medium text-charcoal">{label}</p>
      <div
        className={`relative overflow-hidden rounded-xl border border-dashed border-border bg-warm/60 ${aspectClass}`}
      >
        {value ? (
          <img
            src={resolvePreviewUrl(value)}
            alt={label}
            className="h-full w-full object-cover"
          />
        ) : (
          <div className="flex h-full flex-col items-center justify-center p-4 text-center text-muted-foreground">
            <ImagePlus className="mb-2 h-6 w-6 text-muted-foreground/70" aria-hidden="true" />
            <p className="text-xs font-medium">PNG, JPEG, WebP, or GIF (max 5 MB)</p>
          </div>
        )}

        {isUploading && (
          <div className="absolute inset-0 flex flex-col items-center justify-center gap-2 bg-white/85 px-6">
            <Loader2 className="h-5 w-5 animate-spin text-brand-text" aria-hidden="true" />
            <div className="h-1.5 w-full max-w-[180px] overflow-hidden rounded-full bg-border">
              <div
                className="h-full bg-brand-hover transition-all"
                style={{ width: `${progress}%` }}
              />
            </div>
            <span className="text-xs font-medium text-charcoal">Uploading {progress}%</span>
          </div>
        )}
      </div>

      <input
        ref={inputRef}
        type="file"
        accept="image/png,image/jpeg,image/webp,image/gif"
        className="sr-only"
        onChange={handleFileChange}
        aria-label={`Upload ${label}`}
      />

      <div className="flex items-center gap-2">
        <Button
          type="button"
          variant="outline"
          size="sm"
          disabled={isUploading}
          onClick={() => inputRef.current?.click()}
        >
          <ImagePlus className="h-3.5 w-3.5" aria-hidden="true" />
          {value ? 'Replace image' : 'Choose image'}
        </Button>
        {value && (
          <Button
            type="button"
            variant="ghost"
            size="sm"
            disabled={isUploading}
            onClick={() => onChange(null)}
            className="text-destructive hover:bg-red-50 hover:text-destructive"
          >
            <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
            Remove
          </Button>
        )}
      </div>
    </div>
  );
}
