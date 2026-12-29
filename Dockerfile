FROM python:3.11-slim

WORKDIR /app

RUN apt-get update && apt-get install -y --no-install-recommends \
    libglib2.0-0 libgl1 fonts-wqy-zenhei && \
    rm -rf /var/lib/apt/lists/*

COPY apps/server/requirements.txt /app/apps/server/requirements.txt
RUN pip install --no-cache-dir -r /app/apps/server/requirements.txt

COPY LICENSE NOTICE THIRD_PARTY_NOTICES.md /app/licenses/
COPY core /app/core
COPY profiles /app/profiles
COPY apps/server /app/apps/server
COPY apps/web /app/apps/web
COPY examples/cucumber/samples /app/examples/cucumber/samples

ENV PYTHONPATH=/app:/app/apps/server \
    DOMAIN_PROFILE=cucumber_disease \
    DETECTOR_BACKEND=mock \
    LLM_PROVIDER=mock \
    APP_PORT=7860

EXPOSE 7860

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:7860/api/health', timeout=3)" || exit 1

CMD ["python", "apps/server/app.py"]
