FROM python:3.12-slim
# Pick up OS security fixes released after the base image (Trivy scan in CI).
RUN apt-get update && apt-get upgrade -y && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY simulator.py .
USER nobody
CMD ["python", "-u", "simulator.py"]
