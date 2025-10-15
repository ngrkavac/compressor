package com.example.compression.model;

public record Request(Action action, String reasoning) { // explanation of why this action was chosen (can be null))

}
