package me.zer0m1nd.thaumacont.base.migration;

import java.util.Set;

/** Preserve authored messages and quoted text when updating an old command block or minecart. */
final class SavedCommands {
    private static final Set<String> MESSAGE = Set.of("say", "me", "teammsg", "tm");
    private static final Set<String> TARGET_AND_MESSAGE = Set.of("msg", "tell", "w", "kick", "ban", "ban-ip");
    // Quoted values can be literal text even if they have exactly the spelling of an item ID.
    private static final Set<String> ID_FIELDS = Set.of("id", "Id", "Name", "Dimension", "dimension", "type", "item",
            "block", "entity", "biome", "recipe", "function", "sound", "font", "Potion", "LootTable", "loot_table",
            "AttributeName", "key", "condition", "K", "predicate");

    private SavedCommands() {}

    static String migrate(String command) {
        if (command.indexOf(':') < 0 && !command.contains("translate")) return command;
        int limit = messageStart(command);
        StringBuilder out = new StringBuilder(command.length());
        int start = 0;
        for (int i=0; i<limit;) {
            char q = command.charAt(i);
            if (q != '"' && q != '\'') { i++; continue; }
            out.append(SeriesNamespaces.reference(command.substring(start,i)));
            int end = quotedEnd(command,i,limit);
            if (end < 0) return out.append(command.substring(i)).toString();
            String value = command.substring(i+1,end);
            int next = whitespace(command,end+1);
            if (value.indexOf('\\') < 0) {
                if (next < limit && command.charAt(next)==':') value = SavedIdentifiers.key(value);
                else {
                    String field = fieldAt(command,i);
                    if ("translate".equals(field)) value = SeriesNamespaces.languageKey(value);
                    else if (ID_FIELDS.contains(field)) value = SeriesNamespaces.reference(value);
                }
            }
            out.append(q).append(value).append(q);
            i = end+1; start=i;
        }
        return out.append(SeriesNamespaces.reference(command.substring(start,limit))).append(command.substring(limit)).toString();
    }

    private static String fieldAt(String s,int quote) {
        int i=quote-1;
        while (i>=0 && Character.isWhitespace(s.charAt(i))) i--;
        if (i<0 || s.charAt(i)!=':' && s.charAt(i)!='=') return "";
        i--; while(i>=0 && Character.isWhitespace(s.charAt(i))) i--;
        if (i<0) return "";
        char q=s.charAt(i);
        boolean quoted=q=='"' || q=='\'';
        if (quoted) i--;
        int end=i+1;
        while (i>=0 && (Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i)=='_')) i--;
        if (quoted && (i<0 || s.charAt(i)!=q)) return "";
        return s.substring(i+1,end);
    }

    private static int quotedEnd(String s, int start, int limit) {
        char q=s.charAt(start);
        for(int i=start+1;i<limit;i++) {
            if(s.charAt(i)=='\\') i++;
            else if(s.charAt(i)==q) return i;
        }
        return -1;
    }

    private static int whitespace(String s, int i) {
        while(i<s.length() && Character.isWhitespace(s.charAt(i))) i++;
        return i;
    }

    private static int wordEnd(String s,int i) {
        int depth=0;
        while(i<s.length()) {
            char c=s.charAt(i);
            if(Character.isWhitespace(c) && depth==0) break;
            if(c=='"' || c=='\'') { int end=quotedEnd(s,i,s.length()); if(end<0) return s.length(); i=end; }
            else if(c=='[' || c=='{') depth++;
            else if(c==']' || c=='}') depth=Math.max(0,depth-1);
            i++;
        }
        return i;
    }

    private static int messageStart(String s) {
        int begin=whitespace(s,0);
        while(begin<s.length()) {
            int end=wordEnd(s,begin);
            String cmd=s.substring(begin,end);
            if(cmd.startsWith("/")) cmd=cmd.substring(1);
            if(cmd.startsWith("minecraft:")) cmd=cmd.substring(10);
            if(MESSAGE.contains(cmd)) return end;
            if(TARGET_AND_MESSAGE.contains(cmd)) return wordEnd(s,whitespace(s,end));
            if(!cmd.equals("execute")) break;
            int i=whitespace(s,end);
            while(i<s.length()) {
                int j=wordEnd(s,i);
                boolean run=s.regionMatches(i,"run",0,3) && j-i==3;
                i=whitespace(s,j);
                if(run) break;
            }
            begin=i;
        }
        return s.length();
    }
}
