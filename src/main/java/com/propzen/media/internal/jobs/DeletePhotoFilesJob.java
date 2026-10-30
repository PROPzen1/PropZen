package com.propzen.media.internal.jobs;

import com.propzen.queue.JobType;
import java.util.List;

/**
 * Delete the S3 files of a photo a dealer removed from a listing.
 */
public record DeletePhotoFilesJob(List<String> keys) {

    public static final JobType<DeletePhotoFilesJob> TYPE = new JobType<>("media-delete-photo-files", DeletePhotoFilesJob.class);
}
