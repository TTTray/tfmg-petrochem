/* Which faces of a model nobody can see. In: number of faces, then for each whether it covers what is behind, its number of corners and the corners. Out: 0 or 1 for each, 1 = never seen.
   Every face is covered with points a third of a pixel apart, right up to its edges, and each is looked at from 400 sides; one free look keeps the face. */
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#define DIRS 400
typedef struct { float a[3], u[3], v[3]; } Tri;
static int free_look(const Tri *t, int n, const float *p, const float *d, int *last) {
    for (int k = -1; k < n; k++) {
        const Tri *q = &t[k < 0 ? *last : k];
        float hx = d[1] * q->v[2] - d[2] * q->v[1], hy = d[2] * q->v[0] - d[0] * q->v[2], hz = d[0] * q->v[1] - d[1] * q->v[0], det = q->u[0] * hx + q->u[1] * hy + q->u[2] * hz;
        if (fabsf(det) < 1e-7f) continue;
        float i = 1 / det, sx = p[0] - q->a[0], sy = p[1] - q->a[1], sz = p[2] - q->a[2], u = (sx * hx + sy * hy + sz * hz) * i;
        if (u < 0 || u > 1) continue;
        float qx = sy * q->u[2] - sz * q->u[1], qy = sz * q->u[0] - sx * q->u[2], qz = sx * q->u[1] - sy * q->u[0], v = (d[0] * qx + d[1] * qy + d[2] * qz) * i;
        if (v < 0 || u + v > 1) continue;
        if ((q->v[0] * qx + q->v[1] * qy + q->v[2] * qz) * i > 1e-3f) { if (k >= 0) *last = k; return 0; }
    }
    return 1;
}
int main(void) {
    int n; if (scanf("%d", &n) != 1) return 1;
    int *solid = malloc(n * sizeof(int)), *c = malloc(n * sizeof(int)), *out = calloc(n, sizeof(int)); float (*f)[16][3] = malloc(n * sizeof *f); Tri *t = malloc(n * 14 * sizeof(Tri)); int m = 0;
    for (int i = 0; i < n; i++) {
        if (scanf("%d %d", &solid[i], &c[i]) != 2 || c[i] > 16) return 1;
        for (int k = 0; k < c[i]; k++) if (scanf("%f %f %f", &f[i][k][0], &f[i][k][1], &f[i][k][2]) != 3) return 1;
        if (solid[i]) for (int k = 1; k + 1 < c[i]; k++, m++) for (int a = 0; a < 3; a++) { t[m].a[a] = f[i][0][a]; t[m].u[a] = f[i][k][a] - f[i][0][a]; t[m].v[a] = f[i][k + 1][a] - f[i][0][a]; }
    }
    static float D[DIRS][3];
    for (int i = 0; i < DIRS; i++) { double s = i * 0.61803398875 - floor(i * 0.61803398875), y = 1 - 2 * s, r = sqrt(1 - y * y), a = i * 2.39996322973 * 7; D[i][0] = cos(a) * r; D[i][1] = y; D[i][2] = sin(a) * r; }
#pragma omp parallel for schedule(dynamic, 4)
    for (int i = 0; i < n; i++) {
        float N[3] = {0, 0, 0}; int seen = 0, last = 0;
        for (int k = 1; k + 1 < c[i]; k++) { float u[3], v[3]; for (int a = 0; a < 3; a++) u[a] = f[i][k][a] - f[i][0][a], v[a] = f[i][k + 1][a] - f[i][0][a]; N[0] += u[1] * v[2] - u[2] * v[1]; N[1] += u[2] * v[0] - u[0] * v[2]; N[2] += u[0] * v[1] - u[1] * v[0]; }
        float l = sqrtf(N[0] * N[0] + N[1] * N[1] + N[2] * N[2]); if (l < 1e-6f) continue; for (int a = 0; a < 3; a++) N[a] /= l;
        for (int k = 1; k + 1 < c[i] && !seen; k++) {
            float *A = f[i][0], *B = f[i][k], *C = f[i][k + 1], e = 0; for (int a = 0; a < 3; a++) { float x = B[a] - A[a], y = C[a] - A[a], z = C[a] - B[a]; e = fmaxf(e, fmaxf(fabsf(x), fmaxf(fabsf(y), fabsf(z)))); }
            int g = (int) ceilf(e * 3); if (g < 6) g = 6; if (g > 240) g = 240;
            /* coarse first, most faces are seen at once */
            for (int step = g > 24 ? 8 : 1; step >= 1 && !seen; step = step == 8 ? 1 : 0) for (int x = 0; x <= g && !seen; x += step) for (int y = 0; x + y <= g && !seen; y += step) {
                float u = (float) x / g, v = (float) y / g, w = 1 - u - v, s = .997f, o = .001f, p[3]; u = u * s + o; v = v * s + o; w = w * s + o;
                for (int a = 0; a < 3; a++) p[a] = A[a] * w + B[a] * u + C[a] * v + N[a] * .01f;
                for (int d = 0; d < DIRS && !seen; d++) if (D[d][0] * N[0] + D[d][1] * N[1] + D[d][2] * N[2] > .01f) seen = free_look(t, m, p, D[d], &last);
            }
        }
        out[i] = !seen;
    }
    for (int i = 0; i < n; i++) putchar(out[i] ? '1' : '0');
    putchar('\n'); return 0;
}
