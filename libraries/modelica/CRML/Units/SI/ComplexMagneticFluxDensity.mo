within CRML.Units.SI;

operator record ComplexMagneticFluxDensity = Complex(redeclare CRML.Units.SI.MagneticFluxDensity re, redeclare CRML.Units.SI.MagneticFluxDensity im) "Complex magnetic flux density" annotation(Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "), version = "1.0");