#!/bin/bash

# Write a script to run your optimizer in this file 
# This script should take 2 command line arguments: a path to 
# the input ir file and a path where the output ir file should
# be created.

set -euo pipefail

path=${1:?Usage: $0 PATH}

# validate
[ -e "$path" ] || { echo "Path not found: $path" >&2; exit 1; }

cd materials/src
java Demo ../../"$path" ../../out.ir
cd ..
cd ..