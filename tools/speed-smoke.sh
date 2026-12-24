#!/usr/bin/env bash
# Explicit bounded check of public LibreSpeed endpoints; not an app performance benchmark.
set -u
for base in https://fra.speedtest.clouvider.net/backend https://lon.speedtest.clouvider.net/backend; do
    echo "Checking $base"
    if result=$(curl --silent --show-error --user-agent ZYVIX/1.2.1 --header "Accept-Encoding: identity" --max-time 25 --connect-timeout 5 --output test-output/speed.bin --write-out '%{http_code} %{content_type}' "$base/garbage.php?ckSize=16&r=zyvix-ci"); then
        bytes=$(wc -c < test-output/speed.bin)
        echo "Download: $result; bytes=$bytes"
        if [[ "$result" == "200 application/octet-stream"* && "$bytes" -eq 16777216 ]]; then
            echo "Download endpoint OK"
        else
            echo "::warning::Download endpoint returned unexpected status, type or size"
        fi
    else
        echo "::warning::Download endpoint could not be reached from this runner"
    fi
    head -c 4000000 /dev/urandom > test-output/payload.bin
    if status=$(curl --silent --show-error --user-agent ZYVIX/1.2.1 --header "Accept-Encoding: identity" --max-time 25 --connect-timeout 5 --output /dev/null --write-out '%{http_code}' --header 'Content-Type: application/octet-stream' --data-binary @test-output/payload.bin "$base/empty.php"); then
        echo "Upload: HTTP $status"
        if [[ "$status" == 2* ]]; then echo "Upload endpoint OK"; else echo "::warning::Upload endpoint returned unexpected status"; fi
    else
        echo "::warning::Upload endpoint could not be reached from this runner"
    fi
done
rm -f test-output/speed.bin test-output/payload.bin
