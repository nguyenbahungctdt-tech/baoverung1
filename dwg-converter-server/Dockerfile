FROM debian:bookworm-slim AS builder

RUN apt-get update && apt-get install -y --no-install-recommends \
    build-essential \
    ca-certificates \
    curl \
    libpcre2-dev \
    python3 \
    && rm -rf /var/lib/apt/lists/*

RUN curl -fsSL https://github.com/LibreDWG/libredwg/releases/download/0.13.3/libredwg-0.13.3.tar.gz -o /tmp/libredwg.tar.gz \
    && tar -xzf /tmp/libredwg.tar.gz -C /tmp \
    && cd /tmp/libredwg-0.13.3 \
    && ./configure --disable-bindings --prefix=/usr/local \
    && make -j"$(nproc)" \
    && make install \
    && ldconfig \
    && rm -rf /tmp/libredwg*

FROM debian:bookworm-slim

RUN apt-get update && apt-get install -y --no-install-recommends \
    libpcre2-8-0 \
    python3 \
    python3-pip \
    && rm -rf /var/lib/apt/lists/*

COPY --from=builder /usr/local/bin/dwg2dxf /usr/local/bin/dwg2dxf
COPY --from=builder /usr/local/lib/libredwg* /usr/local/lib/
RUN ldconfig

WORKDIR /app
COPY requirements.txt .
RUN pip3 install --no-cache-dir --break-system-packages -r requirements.txt

COPY server.py .

EXPOSE 8080
CMD ["sh", "-c", "uvicorn server:app --host 0.0.0.0 --port ${PORT:-8080}"]
