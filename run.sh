#!/bin/bash
# jUtils Center - Java 17+ launcher
# Works with system JDK 17+ (no separate download needed)
export DISPLAY=:0
cd "$HOME/dev/jUtilsCenter"
mvn javafx:run "$@"
