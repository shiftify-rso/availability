{{- define "availability.labels" -}}
{{ include "availability.selectorLabels" . }}
app.kubernetes.io/part-of: shiftify
app.kubernetes.io/version: {{ .Chart.AppVersion | quote }}
helm.sh/chart: {{ printf "%s-%s" .Chart.Name .Chart.Version }}
{{- end }}

{{/* component: the database Jobs (charts/service-db) are also named availability */}}
{{- define "availability.selectorLabels" -}}
app.kubernetes.io/name: availability
app.kubernetes.io/component: api
{{- end }}

{{- define "availability.image" -}}
{{- if .Values.image.digest -}}
{{ .Values.image.repository }}@{{ .Values.image.digest }}
{{- else -}}
{{ .Values.image.repository }}:{{ .Values.image.tag | default .Chart.AppVersion }}
{{- end -}}
{{- end }}
