package com.propzen.media.internal.jobs;

import com.propzen.media.internal.storage.PhotoStorage;
import com.propzen.queue.JobHandler;
import com.propzen.queue.JobType;
import org.springframework.stereotype.Component;

/**
 * Deletes the files of photos removed from a listing. Deleting a file that's already gone is fine, so running
 * twice is harmless.
 */
@Component
class DeletePhotoFilesHandler implements JobHandler<DeletePhotoFilesJob> {

    private final PhotoStorage storage;

    DeletePhotoFilesHandler(PhotoStorage storage) {
        this.storage = storage;
    }

    @Override
    public JobType<DeletePhotoFilesJob> type() {
        return DeletePhotoFilesJob.TYPE;
    }

    @Override
    public void handle(DeletePhotoFilesJob job) {
        storage.delete(job.keys());
    }
}
