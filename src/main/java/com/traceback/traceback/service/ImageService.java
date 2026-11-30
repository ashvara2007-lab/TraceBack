package com.traceback.traceback.service;

import com.mongodb.client.gridfs.model.GridFSFile;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.data.mongodb.gridfs.GridFsOperations;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@Service
public class ImageService {

    private final GridFsTemplate gridFsTemplate;
    private final GridFsOperations gridFsOperations;

    public ImageService(
            GridFsTemplate gridFsTemplate,
            GridFsOperations gridFsOperations
    ) {
        this.gridFsTemplate = gridFsTemplate;
        this.gridFsOperations = gridFsOperations;
    }

    public String storeImage(MultipartFile file) {

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Image file is required");
        }

        String contentType = file.getContentType();

        if (contentType == null || !contentType.startsWith("image/")) {
            throw new IllegalArgumentException("Only image files are allowed");
        }

        try {

            return gridFsTemplate.store(
                    file.getInputStream(),
                    file.getOriginalFilename(),
                    contentType
            ).toString();

        } catch (IOException exception) {
            throw new RuntimeException("Unable to store image");
        }
    }

    public GridFSFile getImage(String imageId) {

        GridFSFile file = gridFsTemplate.findOne(
                org.springframework.data.mongodb.core.query.Query.query(
                        org.springframework.data.mongodb.core.query.Criteria.where("_id")
                                .is(new org.bson.types.ObjectId(imageId))
                )
        );

        if (file == null) {
            throw new IllegalArgumentException("Image not found");
        }

        return file;
    }

    public byte[] getImageBytes(String imageId) {

        GridFSFile file = getImage(imageId);

        try {

            return gridFsOperations.getResource(file)
                    .getContentAsByteArray();

        } catch (IOException exception) {
            throw new RuntimeException("Unable to retrieve image");
        }
    }

    public String getImageContentType(String imageId) {

        GridFSFile file = getImage(imageId);

        return file.getMetadata() != null &&
                file.getMetadata().get("contentType") != null
                ? file.getMetadata().get("contentType").toString()
                : "application/octet-stream";
    }

    public void deleteImage(String imageId) {

        if (imageId != null) {

            gridFsTemplate.delete(
                    org.springframework.data.mongodb.core.query.Query.query(
                            org.springframework.data.mongodb.core.query.Criteria.where("_id")
                                    .is(new org.bson.types.ObjectId(imageId))
                    )
            );
        }
    }
}