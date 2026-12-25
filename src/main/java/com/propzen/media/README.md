# media

Listing photos: presigned S3 upload links (into `uploads/{dealerId}/`), checking a listing's photo list, processing each photo into large/medium/thumb JPEGs plus the unchanged original (in `dealers/{dealerId}/photos/{folder}/`), ordering and cover. Upload bytes go straight from the browser to S3; only the worker reads them. Locally S3 is MinIO, a stand-in that mimics S3.

**Public API:** `ListingPhotos` (check, save, photosOf, coversOf), used by Listings.

**Owns tables:** property_photos

**Inside `internal/`:** web (upload links), domain, persistence, jobs (process a photo, delete removed photos' files), storage (S3 access, local bucket setup, and the TEMPORARY local-only `DemoPhotosUpload` that copies `demo-data/photos/` into the bucket; see `demo-data/README.md`)

Other modules may only use what this folder exposes at its top level, never anything inside `internal/`.
