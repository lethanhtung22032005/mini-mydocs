package com.minimydocs.processing;

import java.util.List;

public record ExtractedPdf(int pageCount, List<PageText> pages) {}
