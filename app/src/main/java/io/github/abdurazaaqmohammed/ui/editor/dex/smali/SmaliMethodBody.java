/*
* Dex-Editor-Android an Advanced Dex Editor for Android 
* Copyright 2024-25, developer-krushna
*
* Redistribution and use in source and binary forms, with or without
* modification, are permitted provided that the following conditions are
* met:
*
*     * Redistributions of source code must retain the above copyright
* notice, this list of conditions and the following disclaimer.
*     * Redistributions in binary form must reproduce the above
* copyright notice, this list of conditions and the following disclaimer
* in the documentation and/or other materials provided with the
* distribution.
*     * Neither the name of developer-krushna nor the names of its
* contributors may be used to endorse or promote products derived from
* this software without specific prior written permission.
*
* THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
* "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
* LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
* A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT
* OWNER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
* SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
* LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
* DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
* THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
* (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
* OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.


*     Please contact Krushna by email mt.modder.hub@gmail.com if you need
*     additional information or have any questions
*/

package io.github.abdurazaaqmohammed.ui.editor.dex.smali;


import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.io.StringReader;

/*
Author @developer-krushna
*/
public class SmaliMethodBody {
    
    private final String smaliFilePath;
    private final String[] methodsToDraw;
    private boolean isExtractClassDetails = false;
    
    public SmaliMethodBody(String smaliFilePath, String[] methodsToDraw, boolean isExtractClassDetails) {
        this.smaliFilePath = smaliFilePath;
        this.methodsToDraw = methodsToDraw;
        this.isExtractClassDetails = isExtractClassDetails;
    }

    /** Extracts {@code .class}/{@code .super} plus one method block from in-memory Smali source. */
    public static String extractMethodSmali(String smaliContent, String methodName) {
        if (smaliContent == null || methodName == null || methodName.isEmpty()) return "";
        try (BufferedReader reader = new BufferedReader(new StringReader(smaliContent))) {
            return parseReader(reader, new String[]{methodName}, true);
        } catch (IOException e) {
            return "";
        }
    }

    public String parseClassInSmali() {
        try (BufferedReader smaliFile = new BufferedReader(new FileReader(smaliFilePath))) {
            return parseReader(smaliFile, methodsToDraw, isExtractClassDetails);
        } catch (IOException e) {
            e.printStackTrace();
            return "";
        }
    }

    private static String parseReader(BufferedReader smaliFile, String[] methodsToDraw, boolean isExtractClassDetails) throws IOException {
        StringBuilder extractedCode = new StringBuilder();
        String line;
        StringBuilder methodBlock = new StringBuilder();
        boolean inMethod = false;

        while ((line = smaliFile.readLine()) != null) {
            String trimLine = line.trim();

            if (isExtractClassDetails && !inMethod) {
                if (trimLine.startsWith(".class") || trimLine.startsWith(".super")) {
                    extractedCode.append(line).append("\n");
                }
            }

            if (trimLine.startsWith(".method")) {
                inMethod = true;
                methodBlock.setLength(0);
                methodBlock.append(line).append("\n");
            } else if (inMethod) {
                methodBlock.append(line).append("\n");
            }

            if (inMethod && trimLine.equals(".end method")) {
                inMethod = false;
                String methodName = extractMethodName(methodBlock.toString());
                if (containsMethod(methodsToDraw, methodName)) {
                    extractedCode.append(methodBlock);
                }
            }
        }
        return extractedCode.toString();
    }

    private static String extractMethodName(String methodBlock) {
        // Extract the method name from the method block
        String[] lines = methodBlock.split("\\n");
        if (lines.length > 0) {
            String firstLine = lines[0].trim();
            String[] splitLine = firstLine.split("\\s+");
            if (splitLine.length > 1 && ".method".equals(splitLine[0])) {
                return splitLine[splitLine.length - 1];
            }
        }
        return "";
    }

    private static boolean containsMethod(String[] methodsToDraw, String methodName) {
        // Check if the given array contains the target method name
        if (methodsToDraw == null) {
            return false;
        }
        for (String method : methodsToDraw) {
            if (methodName.endsWith(method)) {
                return true;
            }
        }
        return false;
    }
}
