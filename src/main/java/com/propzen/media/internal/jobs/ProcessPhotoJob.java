package com.propzen.media.internal.jobs;

import com.propzen.queue.JobType;

/**
 * Turn one uploaded photo into its kept original and web versions.
 */
public record ProcessPhotoJob(long photoId) {

    public static final JobType<ProcessPhotoJob> TYPE = new JobType<>("media-process-photo", ProcessPhotoJob.class);
}
