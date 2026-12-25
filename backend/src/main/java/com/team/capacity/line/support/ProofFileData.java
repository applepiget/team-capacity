package com.team.capacity.line.support;

/**
 * 证明图片二进制内容（控制器写流用）。
 */
public class ProofFileData {

    private final byte[] content;

    private final String contentType;

    private final String fileName;

    public ProofFileData(byte[] content, String contentType, String fileName) {
        this.content = content;
        this.contentType = contentType;
        this.fileName = fileName;
    }

    public byte[] getContent() {
        return content;
    }

    public String getContentType() {
        return contentType;
    }

    public String getFileName() {
        return fileName;
    }
}
