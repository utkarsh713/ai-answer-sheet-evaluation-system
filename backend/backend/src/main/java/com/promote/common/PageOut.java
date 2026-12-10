package com.promote.common;

import java.util.List;

public record PageOut<T>(List<T> items, long total, int page, int size) { }
