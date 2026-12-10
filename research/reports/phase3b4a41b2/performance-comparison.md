# Performance comparison

## Interpretation

The strict acceptance criteria are not met. Nine primary metric/phase/case/mode/contrast median ratios are above 1.05; six primary C/A 95% bootstrap upper bounds are at or above 1.10. However, the C/A medians themselves are all at or below 1.05 and no reproducible source-dependent mechanism was isolated. Because Stage 1 wall/thread-CPU repeatability was poor and A/B/C blocks still vary widely, the result is `PHASE_3B4A41B2_REGIONAL_ROUTING_PERFORMANCE_INCONCLUSIVE`, not a confirmed regression and not a performance pass.

Each ratio cell below is `median [95% interval] / block ratios` in the order each phase was run. Ratios above 1 are slower or allocate more. `wall ms`, `thread CPU ms`, and `allocated bytes` are separate gates; process CPU is diagnostic and retained in the CSV.

### Priority cases (six matched blocks)

| Case | Mode | Metric | B/A median [95% CI] / blocks | C/B median [95% CI] / blocks | C/A median [95% CI] / blocks |
|---|---|---|---:|---:|---:|
| adaptive-routing | shared-contracts | wall ms | 0.924 [0.636, 1.088] / 0.415;1.211;0.857;0.888;0.965;0.961 | 1.031 [0.923, 1.144] / 1.228;0.870;0.976;1.059;1.019;1.042 | 0.962 [0.673, 1.027] / 0.510;1.053;0.836;0.940;0.983;1.001 |
| adaptive-routing | shared-contracts | thread CPU ms | 0.961 [0.940, 1.028] / 0.924;1.088;0.969;0.956;0.958;0.964 | 1.000 [0.963, 1.018] / 0.996;0.959;0.967;1.004;1.022;1.014 | 0.969 [0.929, 1.011] / 0.920;1.043;0.937;0.960;0.979;0.978 |
| adaptive-routing | shared-contracts | allocated bytes | 0.999 [0.926, 1.039] / 1.079;0.926;0.999;0.926;0.999;0.999 | 1.079 [0.963, 1.080] / 0.926;1.079;1.080;1.079;1.079;1.000 | 0.999 [0.999, 1.079] / 0.999;0.999;1.079;0.999;1.079;0.999 |
| adaptive-routing | uncached | wall ms | 0.966 [0.659, 1.198] / 0.380;1.248;1.149;0.938;0.971;0.962 | 0.979 [0.878, 1.026] / 0.939;0.818;0.944;1.037;1.014;1.015 | 0.980 [0.665, 1.053] / 0.357;1.021;1.084;0.973;0.984;0.976 |
| adaptive-routing | uncached | thread CPU ms | 0.968 [0.889, 1.087] / 0.815;1.098;1.075;0.973;0.962;0.963 | 0.981 [0.932, 1.015] / 0.970;0.919;0.945;0.993;1.021;1.009 | 0.977 [0.878, 1.013] / 0.790;1.009;1.017;0.966;0.983;0.972 |
| adaptive-routing | uncached | allocated bytes | 0.999 [0.928, 1.038] / 1.077;0.928;0.999;0.928;1.000;0.999 | 1.077 [0.964, 1.077] / 0.928;1.077;1.078;1.077;1.077;1.000 | 1.000 [0.999, 1.077] / 1.000;0.999;1.077;0.999;1.077;0.999 |
| known-unsatisfied | shared-contracts | wall ms | 0.948 [0.503, 1.268] / 0.153;1.320;1.216;0.854;0.942;0.954 | 0.979 [0.696, 1.968] / 2.941;0.826;0.566;0.966;0.994;0.992 | 0.881 [0.569, 1.019] / 0.449;1.091;0.688;0.825;0.936;0.947 |
| known-unsatisfied | shared-contracts | thread CPU ms | 0.955 [0.756, 1.119] / 0.663;1.006;1.231;0.849;0.953;0.957 | 0.993 [0.764, 1.144] / 1.187;1.101;0.569;0.960;0.987;1.000 | 0.878 [0.744, 1.032] / 0.787;1.107;0.700;0.815;0.940;0.957 |
| known-unsatisfied | shared-contracts | allocated bytes | 0.997 [0.931, 1.033] / 1.069;0.931;0.997;0.932;0.996;0.997 | 1.070 [0.967, 1.072] / 0.934;1.069;1.072;1.071;1.072;1.000 | 0.998 [0.996, 1.069] / 0.999;0.995;1.069;0.998;1.068;0.997 |
| known-unsatisfied | uncached | wall ms | 0.962 [0.526, 1.138] / 0.178;1.031;1.245;0.874;0.949;0.975 | 1.048 [0.783, 2.080] / 2.875;1.077;0.576;1.019;1.285;0.991 | 0.928 [0.614, 1.165] / 0.511;1.110;0.717;0.890;1.219;0.966 |
| known-unsatisfied | uncached | thread CPU ms | 0.957 [0.767, 1.139] / 0.651;1.042;1.237;0.884;0.953;0.962 | 1.048 [0.792, 1.391] / 1.484;1.096;0.589;0.994;1.298;1.000 | 0.964 [0.804, 1.189] / 0.966;1.142;0.729;0.878;1.237;0.962 |
| known-unsatisfied | uncached | allocated bytes | 0.998 [0.939, 1.029] / 1.060;0.938;0.997;0.940;0.998;0.998 | 1.061 [0.972, 1.062] / 0.944;1.061;1.062;1.062;1.061;1.000 | 0.999 [0.996, 1.059] / 1.000;0.995;1.060;0.998;1.059;0.998 |
| qualified-lake-free | shared-contracts | wall ms | 0.948 [0.638, 1.027] / 0.404;1.104;0.949;0.872;0.948;0.951 | 1.013 [0.843, 1.040] / 0.707;1.013;1.024;1.056;0.979;1.012 | 0.945 [0.603, 1.045] / 0.285;1.118;0.972;0.921;0.928;0.962 |
| qualified-lake-free | shared-contracts | thread CPU ms | 0.958 [0.872, 1.030] / 0.853;1.062;0.999;0.891;0.956;0.961 | 1.002 [0.898, 1.033] / 0.826;1.010;1.005;1.057;0.970;0.999 | 0.951 [0.816, 1.038] / 0.705;1.072;1.004;0.942;0.927;0.960 |
| qualified-lake-free | shared-contracts | allocated bytes | 0.999 [0.929, 0.999] / 0.999;0.929;0.999;0.929;0.999;0.999 | 1.076 [1.001, 1.076] / 1.001;1.076;1.077;1.075;1.076;1.000 | 1.000 [0.999, 1.075] / 1.000;0.999;1.075;0.999;1.075;0.999 |
| qualified-lake-free | uncached | wall ms | 0.953 [0.728, 1.025] / 0.586;1.078;0.972;0.869;0.950;0.956 | 1.012 [0.829, 1.036] / 0.694;0.964;1.021;1.051;1.010;1.014 | 0.965 [0.660, 1.016] / 0.406;1.040;0.992;0.913;0.959;0.970 |
| qualified-lake-free | uncached | thread CPU ms | 0.961 [0.866, 1.029] / 0.857;1.067;0.992;0.876;0.960;0.963 | 1.007 [0.945, 1.033] / 0.902;0.989;1.018;1.049;1.004;1.009 | 0.968 [0.846, 1.032] / 0.773;1.055;1.010;0.918;0.964;0.972 |
| qualified-lake-free | uncached | allocated bytes | 0.998 [0.932, 0.999] / 0.998;0.932;0.999;0.933;0.999;0.999 | 1.071 [1.001, 1.072] / 1.002;1.071;1.072;1.071;1.072;1.000 | 1.000 [0.999, 1.070] / 1.000;0.999;1.070;0.999;1.070;0.999 |

### Full corpus (three matched blocks)

| Case | Mode | Metric | B/A median [95% CI] / blocks | C/B median [95% CI] / blocks | C/A median [95% CI] / blocks |
|---|---|---|---:|---:|---:|
| adaptive-routing | shared-contracts | wall ms | 0.967 [0.899, 0.980] / 0.980;0.899;0.967 | 0.983 [0.809, 1.018] / 1.018;0.809;0.983 | 0.951 [0.728, 0.998] / 0.998;0.728;0.951 |
| adaptive-routing | shared-contracts | thread CPU ms | 0.976 [0.963, 0.977] / 0.976;0.977;0.963 | 0.988 [0.928, 1.021] / 1.021;0.928;0.988 | 0.952 [0.907, 0.997] / 0.997;0.907;0.952 |
| adaptive-routing | shared-contracts | allocated bytes | 0.999 [0.926, 1.000] / 0.926;1.000;0.999 | 1.000 [0.927, 1.079] / 1.079;1.000;0.927 | 0.999 [0.926, 1.000] / 0.999;1.000;0.926 |
| adaptive-routing | uncached | wall ms | 0.967 [0.849, 0.979] / 0.979;0.849;0.967 | 0.973 [0.865, 1.015] / 1.015;0.865;0.973 | 0.941 [0.735, 0.994] / 0.994;0.735;0.941 |
| adaptive-routing | uncached | thread CPU ms | 0.970 [0.941, 0.980] / 0.980;0.941;0.970 | 0.980 [0.933, 1.016] / 1.016;0.933;0.980 | 0.950 [0.878, 0.995] / 0.995;0.878;0.950 |
| adaptive-routing | uncached | allocated bytes | 0.999 [0.927, 1.000] / 0.927;1.000;0.999 | 1.000 [0.928, 1.078] / 1.078;1.000;0.928 | 0.999 [0.928, 1.000] / 1.000;1.000;0.928 |
| known-unsatisfied | shared-contracts | wall ms | 0.850 [0.783, 1.558] / 0.850;1.558;0.783 | 0.944 [0.633, 1.182] / 0.944;0.633;1.182 | 0.926 [0.803, 0.986] / 0.803;0.986;0.926 |
| known-unsatisfied | shared-contracts | thread CPU ms | 0.821 [0.774, 1.091] / 0.821;1.091;0.774 | 0.978 [0.902, 1.177] / 0.978;0.902;1.177 | 0.911 [0.803, 0.985] / 0.803;0.985;0.911 |
| known-unsatisfied | shared-contracts | allocated bytes | 0.996 [0.929, 0.998] / 0.929;0.998;0.996 | 1.000 [0.933, 1.074] / 1.074;1.000;0.933 | 0.997 [0.929, 0.998] / 0.997;0.998;0.929 |
| known-unsatisfied | uncached | wall ms | 0.885 [0.809, 1.556] / 0.885;1.556;0.809 | 0.985 [0.649, 1.157] / 0.985;0.649;1.157 | 0.935 [0.872, 1.011] / 0.872;1.011;0.935 |
| known-unsatisfied | uncached | thread CPU ms | 0.879 [0.807, 1.134] / 0.879;1.134;0.807 | 0.997 [0.883, 1.153] / 0.997;0.883;1.153 | 0.931 [0.876, 1.001] / 0.876;1.001;0.931 |
| known-unsatisfied | uncached | allocated bytes | 0.997 [0.935, 0.998] / 0.935;0.998;0.997 | 0.999 [0.941, 1.067] / 1.067;0.999;0.941 | 0.997 [0.938, 0.998] / 0.998;0.997;0.938 |
| lake-bearing-scoped-balance | shared-contracts | wall ms | 1.138 [0.748, 1.266] / 0.748;1.138;1.266 | 0.965 [0.760, 1.043] / 0.965;1.043;0.760 | 0.962 [0.722, 1.187] / 0.722;1.187;0.962 |
| lake-bearing-scoped-balance | shared-contracts | thread CPU ms | 1.046 [0.730, 1.268] / 0.730;1.046;1.268 | 0.967 [0.748, 1.167] / 0.967;1.167;0.748 | 0.948 [0.706, 1.220] / 0.706;1.220;0.948 |
| lake-bearing-scoped-balance | shared-contracts | allocated bytes | 0.998 [0.930, 1.000] / 0.930;1.000;0.998 | 1.000 [0.932, 1.074] / 1.074;1.000;0.932 | 0.999 [0.930, 1.000] / 0.999;1.000;0.930 |
| lake-bearing-scoped-balance | uncached | wall ms | 1.023 [0.759, 1.246] / 0.759;1.023;1.246 | 0.983 [0.760, 1.107] / 0.983;1.107;0.760 | 0.947 [0.746, 1.133] / 0.746;1.133;0.947 |
| lake-bearing-scoped-balance | uncached | thread CPU ms | 0.996 [0.753, 1.256] / 0.753;0.996;1.256 | 0.973 [0.758, 1.201] / 0.973;1.201;0.758 | 0.952 [0.732, 1.196] / 0.732;1.196;0.952 |
| lake-bearing-scoped-balance | uncached | allocated bytes | 0.998 [0.933, 1.000] / 0.933;1.000;0.998 | 1.000 [0.935, 1.070] / 1.070;1.000;0.935 | 0.999 [0.933, 1.000] / 0.999;1.000;0.933 |
| qualified-lake-free | shared-contracts | wall ms | 1.052 [0.879, 1.161] / 1.052;1.161;0.879 | 0.988 [0.579, 1.072] / 0.988;0.579;1.072 | 0.942 [0.672, 1.039] / 1.039;0.672;0.942 |
| qualified-lake-free | shared-contracts | thread CPU ms | 1.048 [0.879, 1.055] / 1.055;1.048;0.879 | 0.990 [0.857, 1.069] / 0.990;0.857;1.069 | 0.940 [0.898, 1.045] / 1.045;0.898;0.940 |
| qualified-lake-free | shared-contracts | allocated bytes | 0.999 [0.976, 0.999] / 0.976;0.999;0.999 | 1.051 [0.929, 1.071] / 1.071;1.051;0.929 | 1.046 [0.928, 1.050] / 1.046;1.050;0.928 |
| qualified-lake-free | uncached | wall ms | 0.908 [0.892, 1.084] / 1.084;0.892;0.908 | 0.994 [0.695, 1.052] / 0.994;0.695;1.052 | 0.955 [0.620, 1.078] / 1.078;0.620;0.955 |
| qualified-lake-free | uncached | thread CPU ms | 1.025 [0.911, 1.075] / 1.075;1.025;0.911 | 0.982 [0.877, 1.043] / 0.982;0.877;1.043 | 0.950 [0.899, 1.056] / 1.056;0.899;0.950 |
| qualified-lake-free | uncached | allocated bytes | 0.999 [0.978, 0.999] / 0.978;0.999;0.999 | 1.048 [0.933, 1.068] / 1.068;1.048;0.933 | 1.044 [0.932, 1.047] / 1.044;1.047;0.932 |
| spatial-transit | shared-contracts | wall ms | 0.991 [0.953, 1.037] / 0.991;1.037;0.953 | 0.980 [0.849, 0.994] / 0.994;0.849;0.980 | 0.934 [0.881, 0.985] / 0.985;0.881;0.934 |
| spatial-transit | shared-contracts | thread CPU ms | 0.986 [0.971, 0.987] / 0.986;0.987;0.971 | 0.976 [0.935, 1.003] / 1.003;0.935;0.976 | 0.948 [0.923, 0.989] / 0.989;0.923;0.948 |
| spatial-transit | shared-contracts | allocated bytes | 0.999 [0.926, 1.000] / 0.926;1.000;0.999 | 1.000 [0.927, 1.079] / 1.079;1.000;0.927 | 0.999 [0.926, 1.000] / 0.999;1.000;0.926 |
| spatial-transit | uncached | wall ms | 0.976 [0.956, 1.024] / 0.976;1.024;0.956 | 0.979 [0.870, 1.002] / 1.002;0.870;0.979 | 0.935 [0.891, 0.978] / 0.978;0.891;0.935 |
| spatial-transit | uncached | thread CPU ms | 0.980 [0.957, 0.984] / 0.980;0.984;0.957 | 0.983 [0.936, 1.002] / 1.002;0.936;0.983 | 0.941 [0.921, 0.982] / 0.982;0.921;0.941 |
| spatial-transit | uncached | allocated bytes | 0.999 [0.927, 1.000] / 0.927;1.000;0.999 | 1.000 [0.928, 1.078] / 1.078;1.000;0.928 | 0.999 [0.928, 1.000] / 0.999;1.000;0.928 |

## Main observations

- A→B includes isolated median signals above 5%: full-corpus RG04 shared-contract wall time is +13.8% with block ratios 0.748, 1.138 and 1.266; full-corpus RG01 shared-contract wall time is +5.2%. The matched blocks disagree in direction.
- B→C has a consistent 6.1–7.9% allocation increase over B for all three priority cases × both modes. Full-corpus RG01 shared-contract allocation is +5.1%. Across A→C, allocation medians remain at or below 1.05 and allocation upper intervals remain below 1.10. The results show B allocation was unusually low in these conditions; they do not explain why.
- C→A time medians remain within 5%, but uncertainty is too wide to pass: full-corpus RG04 wall/thread-CPU bounds reach 1.187/1.220 in shared mode and 1.133/1.196 in uncached mode; priority RG05 uncached reaches 1.165 wall and 1.189 thread CPU. The high full RG04 bounds are driven by one matched block while the other two are below one.
- RG05 remains `UNSATISFIED_CONSTRAINTS` and is reported independently; its runtime does not qualify the geography.

## Source tables

`performance/native-block-comparison.csv` contains the 264 matched process/case/mode/metric rows. `performance/native-comparison-summary.csv` contains the 192 derived ratios and confidence bounds. `performance/native-process-summary.csv` contains per-process medians, MAD, quartiles and range. `performance/native-raw-samples.csv` retains all 2,880 raw generation sample rows, including pilot and diagnostic runs.
