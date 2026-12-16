package com.minimydocs.rag;

import java.util.List;

/** Tách giao diện để sau này đổi được sang kho vector khác. */
public interface RetrievalService {
    List<Match> retrieve(long userId, long documentId, String question);
}
