import { useEffect } from 'react';

/**
 * A full-size view of one photo over a dark overlay. Closes on the backdrop,
 * the close button, or the Escape key. The image itself does not close it, so a
 * click on the photo keeps it open.
 */
function Lightbox({ src, alt, onClose }) {
  useEffect(() => {
    const onKey = (event) => { if (event.key === 'Escape') onClose(); };
    document.addEventListener('keydown', onKey);
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    return () => {
      document.removeEventListener('keydown', onKey);
      document.body.style.overflow = previousOverflow;
    };
  }, [onClose]);

  return (
    <div className="lightbox" role="dialog" aria-modal="true" aria-label={alt || 'Photo'} onClick={onClose}>
      <button type="button" className="lightbox-close" aria-label="Close photo" onClick={onClose}>
        Close
      </button>
      <img className="lightbox-img" src={src} alt={alt || ''} onClick={(event) => event.stopPropagation()} />
    </div>
  );
}

export default Lightbox;
