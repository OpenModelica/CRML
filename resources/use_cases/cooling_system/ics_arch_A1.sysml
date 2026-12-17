package ics_arch_A1 {
    doc /* Title: Architecture model of the Intermediate Cooling System example
        Version: A1
        Description: (Very) simplified architecture where ICS is only composed of three pumps
        Purpose: Test automated generation of bindings */

    // Import packages from SysML v2 Standard Library   
    private import ScalarValues::*;
    private import SequenceFunctions::size;
    private import Views::*;

    // =========================================================
    // Metadata definitions
    // =========================================================
    metadata def ArchitectureSource {
        doc /* Provenance of the architecture description. */
        attribute kind   : String;
    }
    
    @ArchitectureSource {
        kind   = "handwritten";
    }

    // =========================================================
    // Types
    // =========================================================
    // Definition of Pumps Types
    part def PumpA {
        doc /* Pump type A. Specializes no other type. */
        attribute id : String {
            doc /* Pump identifier (equipment tag). */
        }

        attribute NPSH_req : Real[*] ordered nonunique {
            @External;
            doc /* Required NPSH curve, stored as a 2D table with dims [:, 2]:
                 * any number of rows, 2 columns each.
                 * The values are flattened row by row:
                 * (r1c1, r1c2, r2c1, r2c2, ...). */
        }

        assert constraint npshTableShape {
            doc /* Every row of NPSH_req must have exactly 2 columns. */
            size(NPSH_req) % 2 == 0
        }
    }

    // =========================================================
    // Elements
    // =========================================================
    part def ics_system {
        doc /* A1 simplified architecture with only three pumps*/

        part pump1 : PumpA {
            attribute :>> id = "PO1";
            attribute :>> NPSH_req = (0.0, 0.5E5,
                                    5.0, 1.2E5);
        }

        part pump2 : PumpA {
            attribute :>> id = "PO2";
            attribute :>> NPSH_req = (0.0, 0.5E5,
                                  5.0, 1.2E5);
        }

        part pump3 : PumpA {
            attribute :>> id = "PO3";
            attribute :>> NPSH_req = (0.0, 0.5E5,
                                  5.0, 1.2E5);
        }
    }

    part ics_a1 : ics_system;

    // =========================================================
    // Graphical Views
    // =========================================================
    view ics_package_view : GeneralView {
        doc /* Graphical view exposing the package definitions. */
        expose ics_arch_A1;
    }

    view ics_interconnection_view : InterconnectionView {
        doc /* Graphical view showing the internal pump parts inside ics_a1. */
        expose ics_a1;
    }
}