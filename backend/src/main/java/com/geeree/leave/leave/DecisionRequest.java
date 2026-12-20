package com.geeree.leave.leave;

import jakarta.validation.constraints.Size;

/** Body of approve and reject. The comment is optional to approve and required to reject. */
public record DecisionRequest(
        @Size(max = 500, message = "The comment can be at most 500 characters.") String comment) {
}
